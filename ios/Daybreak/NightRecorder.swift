import SwiftUI
import AVFoundation

@MainActor
final class NightRecorder: ObservableObject {
    static let shared = NightRecorder()
    @Published private(set) var active = false
    @Published private(set) var clips: [URL] = []
    @Published var error = ""
    private var recorder: AVAudioRecorder?
    private var task: Task<Void,Never>?
    private var playback: AVAudioPlayer?
    private let files = FileManager.default
    private var folder: URL { URL.applicationSupportDirectory.appending(path: "Night", directoryHint: .isDirectory) }
    private var scratch: URL { folder.appending(path: "current.m4a") }

    private init() {
        try? files.removeItem(at: scratch)
        refresh()
    }

    private func refresh() {
        let all = (try? files.contentsOfDirectory(at: folder, includingPropertiesForKeys: nil)) ?? []
        let saved = all.filter { $0.lastPathComponent.hasPrefix("sound-") && $0.pathExtension == "m4a" }
            .sorted { $0.lastPathComponent > $1.lastPathComponent }
        for clip in saved.dropFirst(12) { try? files.removeItem(at: clip) }
        clips = Array(saved.prefix(12))
    }

    func start() async {
        guard !active else { return }
        error = ""
        guard await AVAudioApplication.requestRecordPermission() else {
            error = "Allow the microphone in Settings to save sound clips."
            return
        }
        guard UIApplication.shared.applicationState == .active, Clock.shared.ringing == nil else { return }
        do {
            playback?.stop()
            var directory = folder
            try files.createDirectory(at: directory, withIntermediateDirectories: true)
            var flags = URLResourceValues()
            flags.isExcludedFromBackup = true
            try directory.setResourceValues(flags)
            let session = AVAudioSession.sharedInstance()
            try session.setCategory(.playAndRecord, options: [.defaultToSpeaker])
            try session.setActive(true)
            active = true
            task = Task { await capture() }
        } catch {
            self.error = error.localizedDescription
            stop()
        }
    }

    private func capture() async {
        let end = Date().addingTimeInterval(8 * 60 * 60)
        var nextClip = Date.distantPast
        do {
            while !Task.isCancelled && active && Date() < end {
                let mic = try AVAudioRecorder(url: scratch, settings: [
                    AVFormatIDKey: kAudioFormatMPEG4AAC, AVSampleRateKey: 16000,
                    AVNumberOfChannelsKey: 1, AVEncoderBitRateKey: 32000])
                recorder = mic
                mic.isMeteringEnabled = true
                guard mic.record(forDuration: 10) else { throw CocoaError(.fileWriteUnknown) }
                var loud = 0
                for _ in 0..<16 {
                    try await Task.sleep(for: .milliseconds(500))
                    guard mic.isRecording else { throw CocoaError(.fileWriteUnknown) }
                    mic.updateMeters()
                    if mic.peakPower(forChannel: 0) > -18 { loud += 1 }
                }
                mic.stop()
                recorder = nil
                if loud >= 2 && Date() >= nextClip {
                    let filename = "sound-\(Int(Date().timeIntervalSince1970)).m4a"
                    try files.moveItem(at: scratch, to: folder.appending(path: filename))
                    nextClip = Date().addingTimeInterval(60)
                    refresh()
                } else { try? files.removeItem(at: scratch) }
            }
        } catch is CancellationError { return }
        catch { self.error = "Recording stopped. Check the microphone and available space." }
        stop()
    }

    func stop() {
        playback?.stop()
        guard active || recorder != nil else { return }
        active = false
        task?.cancel()
        task = nil
        recorder?.stop()
        recorder = nil
        try? files.removeItem(at: scratch)
        try? AVAudioSession.sharedInstance().setActive(false, options: .notifyOthersOnDeactivation)
    }

    func play(_ url: URL) {
        guard !active else { return }
        try? AVAudioSession.sharedInstance().setCategory(.playback)
        playback = try? AVAudioPlayer(contentsOf: url)
        playback?.play()
    }

    func clear() {
        playback?.stop()
        for clip in clips { try? files.removeItem(at: clip) }
        refresh()
    }
}

struct NightClips: View {
    @ObservedObject var mic: NightRecorder
    let stopAmbient: () -> Void
    @State private var consent = false
    @State private var deleting = false
    var body: some View {
        Section("Night recordings") {
            Button(mic.active ? "Stop microphone" : "Listen for loud sounds") {
                if mic.active { mic.stop() } else { consent = true }
            }
            .alert("Record night sounds?", isPresented: $consent) {
                Button("Cancel", role: .cancel) {}
                Button("Start listening") {
                    stopAmbient()
                    Task { await mic.start() }
                }
            } message: {
                Text("Start only with everyone’s consent. The microphone listens for up to 8 hours, including while locked. Loud sounds may include voices. Only the last 12 loud clips stay on this iPhone.")
            }
            if mic.active { Label("Microphone on", systemImage: "mic.fill").foregroundStyle(.orange) }
            if !mic.error.isEmpty { Text(mic.error).foregroundStyle(.orange) }
            Text("Review possible snoring or other noises. Clips cannot tell you which sounds were snoring or identify sleep stages.").font(.footnote)
            ForEach(mic.clips, id: \.self) { clip in
                let seconds = Double(clip.deletingPathExtension().lastPathComponent.dropFirst(6)) ?? 0
                Button {
                    stopAmbient()
                    mic.play(clip)
                } label: {
                    Label(Date(timeIntervalSince1970: seconds).formatted(date: .abbreviated, time: .standard), systemImage: "play.fill")
                }.disabled(mic.active)
            }
            if !mic.clips.isEmpty {
                Button("Delete saved clips", role: .destructive) { deleting = true }
                    .confirmationDialog("Delete all saved sound clips?", isPresented: $deleting) {
                        Button("Delete clips", role: .destructive) { mic.clear() }
                    }
            }
        }
    }
}
