import AppKit
import SwiftUI

struct DownloadsView: View {
    @EnvironmentObject private var downloads: DownloadManager
    @Environment(\.accent) private var accent

    var body: some View {
        let jobs = downloads.jobs
        let active = jobs.filter { $0.state.isActive }
        let queued = jobs.filter { $0.state == .queued }.reversed()   // next to start first
        let failed = jobs.filter { $0.state == .failed }
        let anyRunning = jobs.contains { $0.state == .running || $0.state == .processing || $0.state == .queued }
        let anyPaused = jobs.contains { $0.state == .paused }

        Page {
            HStack {
                Text("Downloads").pageTitle()
                Spacer()
                if anyRunning || anyPaused {
                    PillButton(title: anyRunning ? "Pause all" : "Resume all", icon: anyRunning ? .pause : .play,
                               primary: false, height: 44) {
                        anyRunning ? downloads.pauseAll() : downloads.resumeAll()
                    }
                }
            }

            throughputCard(activeCount: active.count, queuedCount: queued.count).padding(.top, 20)

            if active.isEmpty && queued.isEmpty && failed.isEmpty {
                Text("Nothing downloading. Copy a link and Grabby offers it on Home.").sub()
                    .padding(.horizontal, 4).padding(.top, 20)
            }

            if !active.isEmpty {
                groupLabel("Active", active.count)
                VStack(spacing: 10) {
                    ForEach(active) { ActiveCard(job: $0) }
                }
            }

            if !queued.isEmpty || !failed.isEmpty {
                groupLabel("Queue", queued.count + failed.count)
                VStack(spacing: 8) {
                    ForEach(Array(queued.enumerated()), id: \.element.id) { index, job in
                        QueueRow(job: job, first: index == 0)
                    }
                    ForEach(failed) { QueueRow(job: $0, first: false) }
                }
            }
        }
    }

    private func groupLabel(_ title: String, _ count: Int) -> some View {
        HStack(spacing: 8) {
            Eyebrow(text: title)
            Text("\(count)").font(GFont.mono(11, 500)).foregroundStyle(D.faint)
        }
        .padding(.horizontal, 4).padding(.top, 28).padding(.bottom, 12)
    }

    private func throughputCard(activeCount: Int, queuedCount: Int) -> some View {
        let now = downloads.throughput.last ?? 0
        return VStack(alignment: .leading, spacing: 14) {
            HStack(alignment: .firstTextBaseline) {
                VStack(alignment: .leading, spacing: 6) {
                    Eyebrow(text: "Throughput")
                    HStack(alignment: .firstTextBaseline, spacing: 6) {
                        Text(String(format: "%.1f", now)).font(GFont.grotesk(36, 600)).tracking(-1.2)
                            .foregroundStyle(D.text).monospacedDigit()
                            .contentTransition(.numericText())
                        Text("MB/s").font(GFont.mono(13, 500)).foregroundStyle(D.text3)
                    }
                }
                Spacer()
                Text("\(activeCount) active · \(queuedCount) queued").monoMeta(D.text3, size: 12)
            }
            Sparkline(samples: downloads.throughput, color: accent).frame(height: 64)
        }
        .padding(18)
        .darkCard()
        .animation(.easeOut(duration: 0.3), value: now)
    }
}

private struct ActiveCard: View {
    @ObservedObject var job: DownloadJob
    @EnvironmentObject private var downloads: DownloadManager
    @Environment(\.accent) private var accent

    var body: some View {
        let paused = job.state == .paused
        VStack(alignment: .leading, spacing: 14) {
            HStack(alignment: .center, spacing: 14) {
                Thumb(url: job.request.thumbnailURL)
                    .frame(width: 72, height: 72)
                    .clipShape(RoundedRectangle(cornerRadius: 16, style: .continuous))
                    .overlay(alignment: .topLeading) {
                        PlatformBadge(platform: job.request.platform, size: 18).padding(5)
                    }
                VStack(alignment: .leading, spacing: 6) {
                    Text(job.title).font(GFont.inter(14.5, 600)).foregroundStyle(D.text).lineLimit(2)
                    Text(statusText).sub(D.text3).lineLimit(1)
                }
                Spacer(minLength: 8)
                Text("\(Int(job.fraction * 100))%").font(GFont.grotesk(26, 600)).tracking(-0.8)
                    .foregroundStyle(paused ? D.text3 : accent).monospacedDigit()
            }
            SegmentedBar(fraction: job.fraction, height: 10, fill: paused ? D.faint : accent)
            HStack(spacing: 10) {
                Text(meta).monoMeta(size: 11.5).lineLimit(1)
                Spacer()
                IconBox(symbol: paused ? .play : .pause, label: paused ? "Resume download" : "Pause download",
                        size: 38, iconSize: 16, radius: 12, background: D.raised, border: D.lineRaised) {
                    paused ? downloads.resume(job) : downloads.pause(job)
                }
                .disabled(job.state == .processing)
                IconBox(symbol: .close, label: "Cancel download", size: 38, iconSize: 15, radius: 12,
                        background: D.raised, border: D.lineRaised, tint: D.text3) {
                    downloads.cancel(job)
                    downloads.remove(job)
                }
            }
        }
        .padding(16)
        .darkCard()
    }

    private var statusText: String {
        switch job.state {
        case .paused: return "\(job.request.qualityLabel) · Paused"
        case .processing: return "\(job.request.qualityLabel) · \(job.statusLine)"
        default: return "\(job.request.qualityLabel) · \(job.statusLine)"
        }
    }

    private var meta: String {
        var parts: [String] = []
        if job.totalBytes > 0 {
            parts.append(Pretty.progress(job.downloadedBytes, job.totalBytes))
        } else if job.request.expectedBytes > 0 {
            parts.append("≈ \(Pretty.bytes(job.request.expectedBytes))")
        }
        if job.state == .running {
            let rate = Pretty.rate(job.speed), eta = Pretty.eta(job.eta)
            if !rate.isEmpty { parts.append(rate) }
            if !eta.isEmpty { parts.append(eta) }
        }
        return parts.isEmpty ? " " : parts.joined(separator: " · ")
    }
}

private struct QueueRow: View {
    @ObservedObject var job: DownloadJob
    var first: Bool
    @EnvironmentObject private var downloads: DownloadManager
    @Environment(\.accent) private var accent

    var body: some View {
        let failed = job.state == .failed
        HStack(spacing: 12) {
            Thumb(url: job.request.thumbnailURL)
                .frame(width: 48, height: 48)
                .clipShape(RoundedRectangle(cornerRadius: 12, style: .continuous))
                .opacity(failed ? 0.6 : 1)
            VStack(alignment: .leading, spacing: 4) {
                Text(job.title).label14().lineLimit(1)
                if failed {
                    Text(job.errorText ?? "Failed").font(GFont.inter(12)).foregroundStyle(D.errorText)
                        .lineLimit(2).help(job.errorText ?? "")
                } else {
                    HStack(spacing: 8) {
                        Text(first ? "NEXT" : "WAITING").font(GFont.mono(10, 600))
                            .foregroundStyle(first ? D.ink : D.text3)
                            .padding(.horizontal, 6).padding(.vertical, 2)
                            .background(RoundedRectangle(cornerRadius: 6).fill(first ? accent : D.chip))
                        Text(job.request.qualityLabel).monoMeta()
                    }
                }
            }
            Spacer(minLength: 8)
            if failed {
                Button { downloads.retry(job) } label: {
                    HStack(spacing: 6) {
                        GIconView(icon: .retry, color: D.text).frame(width: 14, height: 14)
                        Text("Retry").font(GFont.inter(13, 600)).foregroundStyle(D.text)
                    }
                    .padding(.horizontal, 12).frame(height: 36)
                    .background(RoundedRectangle(cornerRadius: 12).fill(D.raised))
                    .overlay(RoundedRectangle(cornerRadius: 12).strokeBorder(D.lineRaised, lineWidth: 1))
                    .contentShape(Rectangle())
                }
                .buttonStyle(.plain)
            }
            IconBox(symbol: .close, label: "Remove from queue", size: 36, iconSize: 15, radius: 12,
                    background: .clear, border: nil, tint: D.muted) {
                if !failed { downloads.cancel(job) }
                downloads.remove(job)
            }
        }
        .padding(12)
        .darkCard(radius: 18)
    }
}
