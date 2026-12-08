import AppKit
import Foundation

@MainActor
final class DownloadJob: ObservableObject, Identifiable {

    enum State {
        case queued
        case running
        case processing
        case paused
        case completed
        case failed
        case cancelled

        var isFinished: Bool {
            switch self {
            case .completed, .failed, .cancelled: return true
            case .queued, .running, .processing, .paused: return false
            }
        }

        var isActive: Bool { self == .running || self == .processing || self == .paused }
    }

    let id = UUID()
    let request: DownloadRequest

    @Published var state: State = .queued {
        didSet { if state != oldValue { onStateChange?() } }
    }
    /// The manager's lists and badge group jobs by state, so it re-renders on
    /// state changes (not on every progress tick).
    var onStateChange: (() -> Void)?
    @Published var fraction: Double = 0
    @Published var statusLine = "Queued"
    @Published var detailLine = ""
    @Published var errorText: String?
    @Published var producedFiles: [String] = []

    /// Progress is indeterminate until the server tells us a total size.
    @Published var hasKnownSize = false

    @Published var speed: Double = 0          // bytes/s
    @Published var eta: Double = 0            // seconds
    @Published var downloadedBytes: Int64 = 0
    @Published var totalBytes: Int64 = 0

    /// Pausing kills yt-dlp; this says the kill was a pause, not a cancel.
    var pauseRequested = false

    var process: ManagedProcess?
    /// Set by the manager so a retry waiting between attempts still stops.
    var cancelRequested = false
    private(set) var attempt = 1

    private var recentStderr: [String] = []
    private var progressFloor: Double = 0
    private var currentItemIndex: Int?
    private var sawVideoStream = false

    /// YouTube hands out media URLs it then intermittently refuses, and a stale
    /// or throttled URL cannot be rescued by re-requesting it — only by
    /// extracting fresh ones. These are the failures worth another attempt.
    private static let transientMarkers = [
        "http error 403", "forbidden",
        "http error 429", "too many requests",
        "http error 500", "http error 503",
        "unable to download video data",
        "connection reset", "connection aborted",
        "timed out", "timeout",
        "temporary failure",
    ]

    var failureLooksTransient: Bool {
        let haystack = (recentStderr + [errorText ?? ""])
            .joined(separator: "\n")
            .lowercased()
        return Self.transientMarkers.contains { haystack.contains($0) }
    }

    var failureIsCookieStore: Bool {
        YTDLP.isCookieFailure((recentStderr + [errorText ?? ""]).joined(separator: "\n"))
    }

    init(request: DownloadRequest) {
        self.request = request
    }

    var title: String { request.displayTitle }
    var subtitle: String { request.displaySubtitle }

    /// Where to point Finder — the finished file, else the destination folder.
    var revealURL: URL? {
        if let last = producedFiles.last { return URL(fileURLWithPath: last) }
        guard state == .completed else { return nil }
        return URL(fileURLWithPath: request.destination)
    }

    func apply(_ event: YTDLP.Event) {
        switch event {
        case .progress(let update):
            applyProgress(update)

        case .postProcess(let stage):
            if !state.isFinished {
                state = .processing
                statusLine = stage
                detailLine = ""
            }

        case .finished(let path):
            producedFiles.append(path)

        case .message(let text):
            if text.hasPrefix("ERROR:") {
                errorText = text.replacingOccurrences(of: "ERROR: ", with: "")
            }
        }
    }

    /// Video and audio arrive as two separate downloads that each run 0→100%.
    /// Weighting them keeps a single bar moving forward instead of resetting.
    private static let videoShareOfBytes = 0.92

    private func applyProgress(_ update: YTDLP.ProgressUpdate) {
        guard !state.isFinished else { return }
        state = .running

        if update.totalBytes != nil { hasKnownSize = true }

        // A new playlist entry starts its own stream sequence.
        if update.playlistIndex != currentItemIndex {
            currentItemIndex = update.playlistIndex
            sawVideoStream = false
            progressFloor = 0
        }
        if update.role == .videoOnly { sawVideoStream = true }

        let streamFraction = update.fraction ?? 0
        let itemFraction: Double
        let streamLabel: String

        switch update.role {
        case .videoOnly:
            itemFraction = streamFraction * Self.videoShareOfBytes
            streamLabel = "Downloading video"
        case .audioOnly where sawVideoStream:
            itemFraction = Self.videoShareOfBytes
                + streamFraction * (1 - Self.videoShareOfBytes)
            streamLabel = "Downloading audio"
        case .audioOnly:
            itemFraction = streamFraction
            streamLabel = "Downloading audio"
        case .combined:
            itemFraction = streamFraction
            streamLabel = "Downloading"
        }

        // For a playlist, fold the current item's progress into the overall count.
        let overall: Double
        if let total = update.playlistTotal, total > 1, let index = update.playlistIndex {
            overall = min(1, (Double(index - 1) + itemFraction) / Double(total))
            statusLine = "Item \(index) of \(total)"
            if let itemTitle = update.title, !itemTitle.isEmpty {
                statusLine += " · \(itemTitle)"
            }
        } else {
            overall = itemFraction
            statusLine = update.status == "finished" && itemFraction >= 1
                ? "Download complete"
                : streamLabel
        }

        fraction = max(progressFloor, overall)
        progressFloor = fraction
        speed = update.speed ?? 0
        eta = update.eta ?? 0
        downloadedBytes = update.downloadedBytes ?? downloadedBytes
        totalBytes = update.totalBytes ?? totalBytes

        var parts: [String] = []
        if let done = update.downloadedBytes {
            if let total = update.totalBytes {
                parts.append("\(Pretty.bytes(done)) of \(Pretty.bytes(total))")
            } else {
                parts.append(Pretty.bytes(done))
            }
        }
        let speed = Pretty.speed(update.speed)
        if !speed.isEmpty { parts.append(speed) }
        let eta = Pretty.eta(update.eta)
        if !eta.isEmpty { parts.append(eta) }
        detailLine = parts.joined(separator: "  ·  ")
    }

    func noteStderr(_ line: String) {
        recentStderr.append(line)
        if recentStderr.count > 40 { recentStderr.removeFirst() }
    }

    /// Each attempt starts from a clean slate: fresh URLs mean fresh byte counts.
    func beginAttempt(_ number: Int, of total: Int, process: ManagedProcess) {
        self.process = process
        attempt = number
        state = .running
        errorText = nil
        recentStderr.removeAll()
        progressFloor = 0
        currentItemIndex = nil
        sawVideoStream = false
        fraction = 0
        hasKnownSize = false
        detailLine = ""
        statusLine = number == 1
            ? "Starting…"
            : "Retrying — attempt \(number) of \(total)"
    }

    func noteWaitingToRetry(seconds: Int, nextAttempt: Int, of total: Int) {
        state = .running
        fraction = 0
        hasKnownSize = false
        statusLine = "Refused by the server — retrying in \(seconds)s"
        detailLine = "Attempt \(nextAttempt) of \(total)"
    }

    func finish(exitCode: Int32, cancelled: Bool) {
        speed = 0
        if cancelled && pauseRequested {
            state = .paused
            statusLine = "Paused"
            detailLine = ""
            return
        }
        if cancelled {
            state = .cancelled
            statusLine = "Cancelled"
            detailLine = ""
            return
        }
        if exitCode == 0 {
            state = .completed
            fraction = 1
            statusLine = "Completed"
            detailLine = producedFiles.count > 1
                ? "\(producedFiles.count) files saved"
                : (producedFiles.last.map { ($0 as NSString).lastPathComponent } ?? "")
        } else {
            let wasTransient = failureLooksTransient
            state = .failed
            statusLine = "Failed"
            var reason = errorText
                ?? YTDLP.cleanErrorText(recentStderr.joined(separator: "\n"))
                ?? "yt-dlp exited with code \(exitCode)"
            if attempt > 1 {
                reason += " (gave up after \(attempt) attempts)"
            }
            if wasTransient {
                reason += " — the site is rate-limiting this connection. "
                    + "Wait a few minutes before trying again, and turn on "
                    + "browser cookies in Settings, which raises the limit a lot."
            }
            errorText = reason
            detailLine = reason
        }
    }

    func fail(_ message: String) {
        state = .failed
        statusLine = "Failed"
        errorText = message
        detailLine = message
    }
}

@MainActor
final class DownloadManager: ObservableObject {

    @Published private(set) var jobs: [DownloadJob] = []

    /// Combined MB/s, one sample a second; the Downloads graph draws these.
    @Published private(set) var throughput: [Double] = Array(repeating: 0, count: 24)
    @Published var toast: String?

    let library = Library()
    private var sampler: Timer?

    init() {
        sampler = Timer.scheduledTimer(withTimeInterval: 1, repeats: true) { [weak self] _ in
            Task { @MainActor in self?.sample() }
        }
        if !prefs.importedLegacyLibrary {
            library.importLegacy(from: prefs.destination)
            prefs.importedLegacyLibrary = true
        }
    }

    private func sample() {
        let mbps = jobs.filter { $0.state == .running }.reduce(0) { $0 + $1.speed } / 1_000_000
        throughput.append(mbps)
        if throughput.count > 24 { throughput.removeFirst(throughput.count - 24) }
    }

    /// Queued, running and paused — what the Downloads badge counts.
    var badgeCount: Int { jobs.filter { !$0.state.isFinished }.count }

    /// How many times to re-run yt-dlp from scratch when a download is refused.
    static let maxAttempts = 4

    /// Seconds to wait before each retry. A 403 usually means the site has
    /// started rate-limiting this connection, and hammering it a few seconds
    /// later deepens the block rather than clearing it — so the gaps widen
    /// enough to give the limit real time to lapse.
    static let retryBackoff = [5, 20, 60]

    private let prefs = Prefs.shared
    private var activeCount = 0

    var activeJobs: [DownloadJob] { jobs.filter { !$0.state.isFinished } }
    var hasFinishedJobs: Bool { jobs.contains { $0.state.isFinished } }

    func enqueue(_ request: DownloadRequest) {
        let job = track(DownloadJob(request: request))
        jobs.insert(job, at: 0)
        pump()
    }

    private func track(_ job: DownloadJob) -> DownloadJob {
        job.onStateChange = { [weak self] in self?.objectWillChange.send() }
        return job
    }

    func clearToast() { toast = nil }

    func cancel(_ job: DownloadJob) {
        // Flagged as well as signalled, so a job waiting between retry attempts
        // (when there is no live process) still stops.
        job.cancelRequested = true
        if job.state == .queued {
            job.state = .cancelled
            job.statusLine = "Cancelled"
            pump()
            return
        }
        job.process?.cancel()
    }

    /// yt-dlp can't pause, so this stops it and keeps its .part file; resume
    /// runs the same command again and yt-dlp picks the partial file up.
    func pause(_ job: DownloadJob) {
        job.pauseRequested = true
        if job.state == .queued {
            job.state = .paused
            job.statusLine = "Paused"
            return
        }
        job.process?.cancel()
    }

    func resume(_ job: DownloadJob) {
        guard job.state == .paused else { return }
        job.pauseRequested = false
        job.cancelRequested = false
        job.state = .queued
        job.statusLine = "Waiting"
        pump()
    }

    func pauseAll() { jobs.filter { $0.state == .queued || $0.state == .running || $0.state == .processing }.forEach(pause) }
    func resumeAll() { jobs.filter { $0.state == .paused }.forEach(resume) }

    func remove(_ job: DownloadJob) {
        if !job.state.isFinished { job.process?.cancel() }
        jobs.removeAll { $0.id == job.id }
    }

    func clearFinished() {
        jobs.removeAll { $0.state.isFinished }
    }

    func retry(_ job: DownloadJob) {
        let fresh = track(DownloadJob(request: job.request))
        if let index = jobs.firstIndex(where: { $0.id == job.id }) {
            jobs[index] = fresh
        } else {
            jobs.insert(fresh, at: 0)
        }
        pump()
    }

    /// Starts queued jobs until the concurrency limit is reached.
    private func pump() {
        while activeCount < max(1, prefs.maxConcurrentDownloads),
              let next = jobs.last(where: { $0.state == .queued }) {
            start(next)
        }
    }

    private func start(_ job: DownloadJob) {
        guard let tool = YTDLP.ytdlpPath(preferring: prefs.ytdlpOverride) else {
            job.fail(RunnerError.toolMissing("yt-dlp").localizedDescription)
            return
        }

        // Create the destination up front so a missing folder fails loudly here
        // rather than deep inside yt-dlp.
        try? FileManager.default.createDirectory(
            atPath: job.request.destination, withIntermediateDirectories: true)

        let ffmpeg = YTDLP.ffmpegPath(preferring: prefs.ffmpegOverride)
        var request = job.request
        if CookieStatus.shared.unreadable.contains(request.cookies) { request.cookies = .none }
        let firstArguments = YTDLP.downloadArguments(for: request, ffmpeg: ffmpeg)
        let withoutCookies = YTDLP.downloadArguments(for: { var r = request; r.cookies = .none; return r }(), ffmpeg: ffmpeg)
        let usedCookies = request.cookies

        job.state = .running
        job.statusLine = "Starting…"
        activeCount += 1

        Task { [weak self] in
            var exitCode: Int32 = -1
            var launchError: String?
            var cancelled = false
            var attempt = 1
            var arguments = firstArguments

            while true {
                let process = ManagedProcess(executable: tool, arguments: arguments)
                await MainActor.run {
                    job.beginAttempt(attempt, of: Self.maxAttempts, process: process)
                }

                do {
                    exitCode = try await process.run { line, kind in
                        let event = YTDLP.parse(line: line)
                        Task { @MainActor in
                            if let event {
                                job.apply(event)
                            } else if kind == .stderr {
                                job.noteStderr(line)
                            }
                        }
                    }
                } catch {
                    launchError = error.localizedDescription
                    break
                }

                let stopRequested = await MainActor.run { job.cancelRequested || job.pauseRequested }
                if process.wasCancelled || stopRequested {
                    cancelled = true
                    break
                }
                if exitCode == 0 { break }

                // Let the queued output handlers land before judging the failure.
                try? await Task.sleep(nanoseconds: 200_000_000)

                // The browser refused its cookie store: carry on without it,
                // and don't count that against the retry budget.
                let cookieTrouble = await MainActor.run { job.failureIsCookieStore }
                if cookieTrouble, arguments != withoutCookies {
                    await MainActor.run { CookieStatus.shared.markUnreadable(usedCookies) }
                    arguments = withoutCookies
                    continue
                }

                let worthRetrying = await MainActor.run { job.failureLooksTransient }
                guard worthRetrying, attempt < Self.maxAttempts else { break }

                // Back off a little further each time; re-running yt-dlp from
                // scratch is what produces usable URLs again.
                let delay = Self.retryBackoff[min(attempt - 1, Self.retryBackoff.count - 1)]
                await MainActor.run {
                    job.noteWaitingToRetry(
                        seconds: delay, nextAttempt: attempt + 1, of: Self.maxAttempts)
                }
                try? await Task.sleep(nanoseconds: UInt64(delay) * 1_000_000_000)

                let stopped = await MainActor.run { job.cancelRequested || job.pauseRequested }
                if stopped {
                    cancelled = true
                    break
                }
                attempt += 1
            }

            await MainActor.run {
                guard let self else { return }
                if let launchError {
                    job.fail(launchError)
                } else {
                    job.finish(exitCode: exitCode, cancelled: cancelled)
                    if job.state == .completed {
                        job.producedFiles.forEach { self.library.add(path: $0, request: job.request) }
                        self.toast = "Saved to \((job.request.destination as NSString).abbreviatingWithTildeInPath)"
                        if self.prefs.playSoundOnFinish { NSSound(named: "Glass")?.play() }
                    }
                }
                job.process = nil
                self.activeCount = max(0, self.activeCount - 1)
                self.pump()
            }
        }
    }
}
