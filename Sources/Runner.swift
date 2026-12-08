import Foundation

// MARK: - Locating the command line tools we shell out to

/// App bundles launched from Finder do not inherit a login shell `PATH`, so
/// Homebrew's `/opt/homebrew/bin` is invisible unless we go looking for it.
enum ToolLocator {

    static let searchDirectories: [String] = [
        "/opt/homebrew/bin",
        "/usr/local/bin",
        "/opt/local/bin",
        "/usr/bin",
        "/bin",
        NSHomeDirectory() + "/.local/bin",
        NSHomeDirectory() + "/bin",
    ]

    /// `PATH` handed to child processes; yt-dlp uses it to find ffmpeg/ffprobe itself.
    static var augmentedPATH: String {
        let inherited = ProcessInfo.processInfo.environment["PATH"] ?? ""
        var seen = Set<String>()
        var parts: [String] = []
        for dir in searchDirectories + inherited.split(separator: ":").map(String.init) {
            if !dir.isEmpty, seen.insert(dir).inserted { parts.append(dir) }
        }
        return parts.joined(separator: ":")
    }

    /// Looks in the usual install locations, then falls back to asking a login shell.
    static func find(_ name: String) -> String? {
        let fm = FileManager.default
        for dir in searchDirectories {
            let path = dir + "/" + name
            if fm.isExecutableFile(atPath: path) { return path }
        }
        return findViaLoginShell(name)
    }

    private static func findViaLoginShell(_ name: String) -> String? {
        let shell = ProcessInfo.processInfo.environment["SHELL"] ?? "/bin/zsh"
        let process = Process()
        process.executableURL = URL(fileURLWithPath: shell)
        process.arguments = ["-lc", "command -v \(name)"]
        let pipe = Pipe()
        process.standardOutput = pipe
        process.standardError = FileHandle.nullDevice
        do {
            try process.run()
        } catch {
            return nil
        }
        let data = pipe.fileHandleForReading.readDataToEndOfFile()
        process.waitUntilExit()
        let path = String(decoding: data, as: UTF8.self)
            .trimmingCharacters(in: .whitespacesAndNewlines)
        guard !path.isEmpty, FileManager.default.isExecutableFile(atPath: path) else { return nil }
        return path
    }
}

// MARK: - Process plumbing

enum StreamKind {
    case stdout
    case stderr
}

enum RunnerError: LocalizedError {
    case toolMissing(String)
    case launchFailed(String, String)

    var errorDescription: String? {
        switch self {
        case .toolMissing(let name):
            return "\(name) was not found. Install it with `brew install \(name)`, or set its path in Settings."
        case .launchFailed(let exe, let message):
            return "Could not launch \(exe): \(message)"
        }
    }
}

/// A child process whose stdout/stderr are delivered a line at a time, and which
/// can be cancelled from the UI.
final class ManagedProcess: @unchecked Sendable {

    private let process = Process()
    private let outPipe = Pipe()
    private let errPipe = Pipe()
    private let lock = NSLock()
    private var outRemainder = Data()
    private var errRemainder = Data()

    let executable: String
    let arguments: [String]

    private(set) var wasCancelled = false

    init(executable: String, arguments: [String]) {
        self.executable = executable
        self.arguments = arguments
    }

    /// Ask the process to stop, escalating to SIGKILL if it ignores SIGTERM.
    /// yt-dlp forwards termination to its ffmpeg children.
    func cancel() {
        lock.lock()
        wasCancelled = true
        lock.unlock()
        guard process.isRunning else { return }
        let pid = process.processIdentifier
        process.terminate()
        DispatchQueue.global().asyncAfter(deadline: .now() + 3) {
            if pid > 0 { kill(pid, SIGKILL) }
        }
    }

    /// Runs to completion, invoking `onLine` off the main thread for each output line.
    func run(onLine: @escaping (String, StreamKind) -> Void) async throws -> Int32 {
        process.executableURL = URL(fileURLWithPath: executable)
        process.arguments = arguments
        process.standardOutput = outPipe
        process.standardError = errPipe
        process.standardInput = FileHandle.nullDevice

        var environment = ProcessInfo.processInfo.environment
        environment["PATH"] = ToolLocator.augmentedPATH
        environment["LC_ALL"] = "en_US.UTF-8"
        environment["PYTHONUNBUFFERED"] = "1"
        process.environment = environment

        outPipe.fileHandleForReading.readabilityHandler = { [weak self] handle in
            self?.consume(handle.availableData, kind: .stdout, onLine: onLine)
        }
        errPipe.fileHandleForReading.readabilityHandler = { [weak self] handle in
            self?.consume(handle.availableData, kind: .stderr, onLine: onLine)
        }

        return try await withCheckedThrowingContinuation { continuation in
            process.terminationHandler = { [weak self] finished in
                guard let self else {
                    continuation.resume(returning: finished.terminationStatus)
                    return
                }
                self.outPipe.fileHandleForReading.readabilityHandler = nil
                self.errPipe.fileHandleForReading.readabilityHandler = nil
                if let tail = try? self.outPipe.fileHandleForReading.readToEnd() {
                    self.consume(tail, kind: .stdout, onLine: onLine)
                }
                if let tail = try? self.errPipe.fileHandleForReading.readToEnd() {
                    self.consume(tail, kind: .stderr, onLine: onLine)
                }
                self.flushRemainders(onLine: onLine)
                continuation.resume(returning: finished.terminationStatus)
            }
            do {
                try process.run()
            } catch {
                continuation.resume(
                    throwing: RunnerError.launchFailed(executable, error.localizedDescription))
            }
        }
    }

    /// Splits on both `\n` and `\r` — yt-dlp uses carriage returns for in-place
    /// progress updates even when `--newline` is set for some post-processors.
    private func consume(_ data: Data, kind: StreamKind, onLine: (String, StreamKind) -> Void) {
        guard !data.isEmpty else { return }

        lock.lock()
        var buffer = (kind == .stdout) ? outRemainder : errRemainder
        buffer.append(data)
        var lines: [String] = []
        while let index = buffer.firstIndex(where: { $0 == 0x0A || $0 == 0x0D }) {
            let slice = buffer[buffer.startIndex..<index]
            if !slice.isEmpty { lines.append(String(decoding: slice, as: UTF8.self)) }
            buffer.removeSubrange(buffer.startIndex...index)
        }
        if kind == .stdout { outRemainder = buffer } else { errRemainder = buffer }
        lock.unlock()

        for line in lines { onLine(line, kind) }
    }

    private func flushRemainders(onLine: (String, StreamKind) -> Void) {
        lock.lock()
        let out = outRemainder, err = errRemainder
        outRemainder = Data()
        errRemainder = Data()
        lock.unlock()

        if !out.isEmpty { onLine(String(decoding: out, as: UTF8.self), .stdout) }
        if !err.isEmpty { onLine(String(decoding: err, as: UTF8.self), .stderr) }
    }
}

struct CapturedOutput {
    var exitCode: Int32
    var stdout: Data
    var stderr: String
}

enum Runner {

    /// Runs a short-lived command and buffers everything it prints. Both pipes are
    /// drained on background queues so large payloads (`yt-dlp -J`) cannot deadlock.
    static func capture(_ executable: String, _ arguments: [String]) async throws -> CapturedOutput {
        try await withCheckedThrowingContinuation { continuation in
            DispatchQueue.global(qos: .userInitiated).async {
                let process = Process()
                process.executableURL = URL(fileURLWithPath: executable)
                process.arguments = arguments
                process.standardInput = FileHandle.nullDevice

                var environment = ProcessInfo.processInfo.environment
                environment["PATH"] = ToolLocator.augmentedPATH
                environment["LC_ALL"] = "en_US.UTF-8"
                process.environment = environment

                let outPipe = Pipe(), errPipe = Pipe()
                process.standardOutput = outPipe
                process.standardError = errPipe

                do {
                    try process.run()
                } catch {
                    continuation.resume(
                        throwing: RunnerError.launchFailed(executable, error.localizedDescription))
                    return
                }

                let group = DispatchGroup()
                var outData = Data()
                var errData = Data()

                group.enter()
                DispatchQueue.global().async {
                    outData = (try? outPipe.fileHandleForReading.readToEnd()) ?? Data()
                    group.leave()
                }
                group.enter()
                DispatchQueue.global().async {
                    errData = (try? errPipe.fileHandleForReading.readToEnd()) ?? Data()
                    group.leave()
                }

                group.wait()
                process.waitUntilExit()

                continuation.resume(returning: CapturedOutput(
                    exitCode: process.terminationStatus,
                    stdout: outData,
                    stderr: String(decoding: errData, as: UTF8.self)))
            }
        }
    }
}

// MARK: - Formatting helpers

enum Pretty {

    /// The design's style: "0.9 MB", "12.4 MB", "212 MB", "1.4 GB".
    static func bytes(_ value: Int64?) -> String {
        guard let value, value > 0 else { return "—" }
        let mb = Double(value) / 1_048_576
        switch mb {
        case ..<0.1: return String(format: "%.0f KB", Double(value) / 1024)
        case ..<100: return String(format: "%.1f MB", mb)
        case ..<1024: return String(format: "%.0f MB", mb)
        default: return String(format: "%.1f GB", mb / 1024)
        }
    }

    /// Both sides in the total's unit: "4.7 / 12.4 MB", "162 / 228 MB".
    static func progress(_ done: Int64, _ total: Int64) -> String {
        guard total > 0 else { return bytes(done) }
        let totalText = bytes(total)
        let mb = Double(total) / 1_048_576
        let d = Double(done) / 1_048_576
        if mb >= 1024 { return String(format: "%.1f / %@", d / 1024, totalText) }
        return String(format: mb >= 100 ? "%.0f / %@" : "%.1f / %@", d, totalText)
    }

    static func rate(_ bytesPerSecond: Double) -> String {
        bytesPerSecond > 0 ? String(format: "%.1f MB/s", bytesPerSecond / 1_000_000) : ""
    }

    static func speed(_ bytesPerSecond: Double?) -> String {
        guard let bytesPerSecond, bytesPerSecond > 0 else { return "" }
        return bytes(Int64(bytesPerSecond)) + "/s"
    }

    static func duration(_ seconds: Double?) -> String {
        guard let seconds, seconds.isFinite, seconds > 0 else { return "" }
        let total = Int(seconds.rounded())
        let hours = total / 3600, minutes = (total % 3600) / 60, secs = total % 60
        return hours > 0
            ? String(format: "%d:%02d:%02d", hours, minutes, secs)
            : String(format: "%d:%02d", minutes, secs)
    }

    static func eta(_ seconds: Double?) -> String {
        guard let text = Optional(duration(seconds)), !text.isEmpty else { return "" }
        return "\(text) left"
    }
}
