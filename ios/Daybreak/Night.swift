import AVFoundation
import SwiftUI
import UserNotifications

struct Night: View {
    @EnvironmentObject private var clock: Clock
    @AppStorage("bedtime") private var start = 0.0
    @AppStorage("rest") private var log = ""
    @AppStorage("reminder") private var reminder = false
    @AppStorage("bedDate") private var bedtime = Date.now.timeIntervalSince1970
    @ObservedObject private var mic = NightRecorder.shared
    @State private var sound: AVAudioPlayer?
    @State private var timer = 15
    @State private var playing = ""
    @State private var error = ""
    @State private var stopTask: Task<Void, Never>?
    var body: some View {
        NavigationStack {
            List {
                Section("Time in bed") {
                    if start > 0 {
                        Text(Date(timeIntervalSince1970: start), style: .timer).font(.largeTitle.monospacedDigit())
                    }
                    Button(start > 0 ? "End night" : "Start night") {
                        if start > 0 {
                            let minutes = max(0, Int((Date.now.timeIntervalSince1970 - start)/60))
                            let row = "\(Date.now.formatted(date: .abbreviated, time: .omitted)) · \(minutes/60)h \(minutes%60)m"
                            log = ([row] + log.components(separatedBy: "\n").filter { !$0.isEmpty }).prefix(14).joined(separator: "\n")
                            start = 0
                            mic.stop()
                            stop()
                        } else { start = Date.now.timeIntervalSince1970 }
                    }
                    if !log.isEmpty { Text(log).font(.subheadline.monospacedDigit()) }
                    Toggle("Bedtime reminder", isOn: $reminder).onChange(of: reminder) { _, _ in updateReminder() }
                    if reminder {
                        DatePicker("Wind down", selection: Binding(get: { Date(timeIntervalSince1970: bedtime) },
                                   set: { bedtime = $0.timeIntervalSince1970; updateReminder() }), displayedComponents: .hourAndMinute)
                    }
                    if !error.isEmpty { Text(error).foregroundStyle(.orange) }
                }
                Section("Sleep sounds") {
                    Picker("Stop after", selection: $timer) {
                        ForEach([5,15,30,60], id: \.self) { Text("\($0) min").tag($0) }
                    }.onChange(of: timer) { _, _ in if sound != nil { resetTimer() } }
                    LazyVGrid(columns: [GridItem(.flexible()), GridItem(.flexible())]) {
                        ForEach(["rain", "surf", "white_noise", "brown_noise"], id: \.self) { name in
                            Button {
                                if playing == name { stop() } else { play(name) }
                            } label: {
                                Label(name.replacingOccurrences(of: "_", with: " ").capitalized,
                                      systemImage: playing == name ? "waveform" : "play.fill")
                                    .frame(maxWidth: .infinity)
                            }.buttonStyle(.bordered)
                        }
                    }.disabled(mic.active)
                    if sound != nil { Button("Stop", action: stop) }
                    Text("Playback stops when the timer ends or you leave Sleep.").font(.footnote)
                }
                NightClips(mic: mic, stopAmbient: stop)
                Section("Morning habits") {
                    let days = Set(clock.history.filter { $0.habit != nil }.map { Calendar.current.startOfDay(for: $0.at) })
                    HStack {
                        ForEach((0...6).reversed(), id: \.self) { i in
                            let day = Calendar.current.date(byAdding: .day, value: -i, to: Date()) ?? Date()
                            VStack {
                                Text(day.formatted(.dateTime.weekday(.narrow))).font(.caption)
                                Image(systemName: days.contains(Calendar.current.startOfDay(for: day)) ? "checkmark.circle.fill" : "circle")
                                    .foregroundStyle(.gold)
                            }.frame(maxWidth: .infinity)
                        }
                    }
                    Text("Complete a Habit mission to mark the day.").font(.footnote)
                }
                Section("Wake-up history") {
                    if clock.history.isEmpty { Text("Complete an alarm to see your morning history.") }
                    ForEach(clock.history.prefix(14)) { entry in
                        VStack(alignment: .leading) {
                            Text(entry.at.formatted(date: .abbreviated, time: .shortened))
                            if let habit = entry.habit { Text(habit).font(.subheadline).foregroundStyle(.gold) }
                            Text("\(entry.count) missions · \(entry.snoozes) snoozes").font(.caption)
                        }
                    }
                    Button("Clear sleep and wake history", role: .destructive) { log = ""; clock.clearHistory() }
                }
            }.navigationTitle("Sleep")
            .onChange(of: clock.ringing) { _, value in if value != nil { stop() } }
            .onDisappear { stop() }
        }
    }

    private func updateReminder() {
        let center = UNUserNotificationCenter.current()
        center.removePendingNotificationRequests(withIdentifiers: ["bedtime"])
        guard reminder else { return }
        Task {
            do {
                guard try await center.requestAuthorization(options: [.alert,.sound]), reminder else {
                    error = "Allow reminders in Settings."
                    reminder = false
                    return
                }
                let content = UNMutableNotificationContent()
                content.title = "Time to wind down"
                content.body = "Start your night in Daybreak."
                content.sound = .default
                let parts = Calendar.current.dateComponents([.hour,.minute], from: Date(timeIntervalSince1970: bedtime))
                let trigger = UNCalendarNotificationTrigger(dateMatching: parts, repeats: true)
                try await center.add(.init(identifier: "bedtime", content: content, trigger: trigger))
                error = ""
            } catch { self.error = error.localizedDescription; reminder = false }
        }
    }

    private func play(_ name: String) {
        stop()
        guard let url = Bundle.main.url(forResource: name, withExtension: "wav") else { return }
        try? AVAudioSession.sharedInstance().setCategory(.playback)
        sound = try? AVAudioPlayer(contentsOf: url)
        sound?.numberOfLoops = -1
        guard sound?.play() == true else {
            stop()
            error = "Unable to play that sound."
            return
        }
        playing = name
        resetTimer()
    }
    private func resetTimer() {
        stopTask?.cancel()
        let duration = timer
        stopTask = Task {
            try? await Task.sleep(for: .seconds(60 * duration))
            if !Task.isCancelled { stop() }
        }
    }
    private func stop() { stopTask?.cancel(); sound?.stop(); sound = nil; playing = "" }
}
