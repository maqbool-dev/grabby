import AppKit
import SwiftUI

struct QueueSection: View {

    @EnvironmentObject private var downloads: DownloadManager

    var body: some View {
        VStack(spacing: 0) {
            header

            if downloads.jobs.isEmpty {
                VStack(spacing: 6) {
                    Image(systemName: "tray")
                        .font(.system(size: 26))
                        .foregroundStyle(.tertiary)
                    Text("Downloads will appear here")
                        .font(.callout)
                        .foregroundStyle(.tertiary)
                }
                .frame(maxWidth: .infinity, maxHeight: .infinity)
                .padding(.vertical, 28)
            } else {
                ScrollView {
                    LazyVStack(spacing: 0) {
                        ForEach(downloads.jobs) { job in
                            JobRow(job: job)
                            Divider().padding(.leading, 84)
                        }
                    }
                }
            }
        }
        .frame(minHeight: 160)
    }

    private var header: some View {
        HStack {
            Text("Downloads")
                .font(.subheadline.weight(.semibold))
            if !downloads.activeJobs.isEmpty {
                Text("\(downloads.activeJobs.count) active")
                    .font(.caption)
                    .foregroundStyle(.secondary)
            }
            Spacer()
            if downloads.hasFinishedJobs {
                Button("Clear finished") { downloads.clearFinished() }
                    .buttonStyle(.link)
                    .font(.callout)
            }
        }
        .padding(.horizontal, 20)
        .padding(.vertical, 10)
    }
}

struct JobRow: View {

    @ObservedObject var job: DownloadJob
    @EnvironmentObject private var downloads: DownloadManager

    var body: some View {
        HStack(alignment: .center, spacing: 12) {
            Thumbnail(url: job.request.thumbnailURL, width: 56, height: 32)

            VStack(alignment: .leading, spacing: 4) {
                HStack(spacing: 6) {
                    Text(job.title)
                        .font(.callout.weight(.medium))
                        .lineLimit(1)
                    kindBadge
                }

                if job.state.isFinished {
                    Text(job.detailLine.isEmpty ? job.statusLine : job.detailLine)
                        .font(.caption)
                        .foregroundStyle(job.state == .failed ? Color.red : .secondary)
                        .lineLimit(2)
                        .textSelection(.enabled)
                } else {
                    ProgressView(value: job.hasKnownSize ? job.fraction : nil,
                                 total: 1)
                        .progressViewStyle(.linear)
                        .frame(height: 4)

                    HStack(spacing: 6) {
                        Text(job.statusLine)
                        if !job.detailLine.isEmpty {
                            Text("·")
                            Text(job.detailLine)
                        }
                    }
                    .font(.caption)
                    .foregroundStyle(.secondary)
                    .lineLimit(1)
                }
            }

            Spacer(minLength: 8)
            controls
        }
        .padding(.horizontal, 20)
        .padding(.vertical, 10)
    }

    @ViewBuilder
    private var kindBadge: some View {
        let text = job.request.kind == .audio
            ? job.request.audioFormat.rawValue.uppercased()
            : qualityText
        Text(text)
            .font(.caption2.weight(.semibold))
            .padding(.horizontal, 5)
            .padding(.vertical, 1)
            .background(
                RoundedRectangle(cornerRadius: 4)
                    .fill(Color.accentColor.opacity(0.16)))
            .foregroundStyle(Color.accentColor)
    }

    private var qualityText: String {
        switch job.request.quality {
        case .best: return "BEST"
        case .height(let value): return "\(value)P"
        }
    }

    @ViewBuilder
    private var controls: some View {
        switch job.state {
        case .queued, .running, .processing:
            Button {
                downloads.cancel(job)
            } label: {
                Image(systemName: "xmark.circle.fill")
                    .foregroundStyle(.secondary)
            }
            .buttonStyle(.plain)
            .help("Cancel")

        case .completed:
            HStack(spacing: 8) {
                Image(systemName: "checkmark.circle.fill")
                    .foregroundStyle(.green)
                Button {
                    reveal()
                } label: {
                    Image(systemName: "magnifyingglass.circle")
                }
                .buttonStyle(.plain)
                .help("Show in Finder")

                removeButton
            }

        case .failed:
            HStack(spacing: 8) {
                Button {
                    downloads.retry(job)
                } label: {
                    Image(systemName: "arrow.clockwise.circle")
                }
                .buttonStyle(.plain)
                .help("Try again")

                removeButton
            }

        case .cancelled:
            HStack(spacing: 8) {
                Button {
                    downloads.retry(job)
                } label: {
                    Image(systemName: "arrow.clockwise.circle")
                }
                .buttonStyle(.plain)
                .help("Try again")

                removeButton
            }
        }
    }

    private var removeButton: some View {
        Button {
            downloads.remove(job)
        } label: {
            Image(systemName: "trash")
                .foregroundStyle(.secondary)
        }
        .buttonStyle(.plain)
        .help("Remove from the list")
    }

    private func reveal() {
        guard let url = job.revealURL else { return }
        if job.producedFiles.isEmpty {
            NSWorkspace.shared.open(url)
        } else {
            NSWorkspace.shared.activateFileViewerSelecting([url])
        }
    }
}
