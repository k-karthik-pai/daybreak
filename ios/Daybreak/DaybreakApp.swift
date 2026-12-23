import SwiftUI
import UserNotifications
import AVFoundation

extension ShapeStyle where Self == Color {
    static var gold: Color { Color(red: 1, green: 0.78, blue: 0.47) }
}

struct Sunrise: View {
    let title: String
    let headline: String
    let detail: String
    var body: some View {
        VStack(alignment: .leading, spacing: 10) {
            Label(title.uppercased(), systemImage: "sunrise.fill")
                .font(.caption.bold()).tracking(1.5).foregroundStyle(.gold)
            Text(headline).font(.system(size: 43, weight: .light, design: .rounded)).minimumScaleFactor(0.65)
            Text(detail).font(.subheadline).foregroundStyle(.white.opacity(0.85))
        }
        .frame(maxWidth: .infinity, minHeight: 115, alignment: .leading).padding(20)
        .background(alignment: .bottomTrailing) {
            ZStack(alignment: .bottomTrailing) {
                LinearGradient(colors: [Color(red: 0.16, green: 0.13, blue: 0.12),
                                        Color(red: 0.49, green: 0.25, blue: 0.17)],
                               startPoint: .leading, endPoint: .trailing)
                Circle().fill(.gold).frame(width: 94).offset(x: -14, y: 26)
                Ellipse().fill(Color(red: 0.25, green: 0.14, blue: 0.13))
                    .frame(width: 190, height: 73).offset(x: 33, y: 44)
            }
        }.clipShape(RoundedRectangle(cornerRadius: 24))
    }
}

@main
struct DaybreakApp: App {
    @StateObject private var clock = Clock.shared
    var body: some Scene {
        WindowGroup {
            Home().environmentObject(clock).preferredColorScheme(.dark).tint(.gold)
                .task { await clock.observe() }
        }
    }
}

struct Home: View {
    @EnvironmentObject private var clock: Clock
    @Environment(\.scenePhase) private var phase
    @State private var draft: Routine?
    @State private var practice: Routine?
    @State private var active = false
    @State private var tab = 0

    var body: some View {
        TabView(selection: $tab) {
            NavigationStack {
                List {
                    TimelineView(.periodic(from: .now, by: 1)) { timeline in
                        header(at: timeline.date)
                    }.listRowInsets(EdgeInsets()).listRowBackground(Color.clear)
                    Section {
                        Button { draft = Routine() } label: { Label("Add alarm", systemImage: "plus.circle.fill") }
                        Menu("Quick nap", systemImage: "moon.zzz") {
                            ForEach([15,20,30,60], id: \.self) { minutes in
                                Button("\(minutes) minutes") { quick(minutes * 60) }
                            }
                        }
                    }
                    Section("Your alarms") {
                        if clock.alarms.isEmpty {
                            Text("Start with math, then scan a barcode in another room.")
                                .foregroundStyle(.secondary)
                        }
                        ForEach(clock.alarms) { item in
                            alarmRow(item)
                        }
                    }
                    Button("Test a math alarm in 10 seconds") { quick(10) }
                }.navigationTitle("Daybreak")
            }.tabItem { Label("Alarms", systemImage: "alarm") }.tag(0)
            NavigationStack {
                List(Mission.allCases) { kind in
                    Button {
                        var item = Routine()
                        item.missions = [kind]
                        if kind.camera { draft = item } else { practice = item }
                    } label: {
                        Label {
                            VStack(alignment: .leading, spacing: 5) {
                                Text(kind.rawValue).font(.headline).foregroundStyle(.white)
                                Text(kind.hint).font(.subheadline).foregroundStyle(.secondary)
                            }.padding(.vertical, 5)
                        } icon: { Image(systemName: kind.icon) }
                    }
                }.navigationTitle("Missions")
            }.tabItem { Label("Missions", systemImage: "scope") }.tag(1)
            Night().tabItem { Label("Sleep", systemImage: "moon") }.tag(2)
        }
        .onReceive(NotificationCenter.default.publisher(for: ForegroundNotice.opened)) { event in
            tab = (event.object as? String) == "bedtime" ? 2 : 0
        }
        .sheet(item: $draft) { item in Editor(item: item) }
        .fullScreenCover(item: $practice) { item in Challenge(item: item, preview: true) }
        .fullScreenCover(isPresented: $active) {
            if let item = clock.ringing { Challenge(item: item, preview: false).id(item.id) }
        }
        .onChange(of: clock.ringing, initial: true) { _, item in
            if item != nil { draft = nil; practice = nil; tab = 0 }
            active = item != nil
        }
        .onChange(of: phase) { _, value in
            if value == .active { clock.foreground() }
        }
        .alert("Daybreak", isPresented: Binding(get: { clock.error != nil }, set: { if !$0 { clock.error = nil } })) {
            Button("OK") { clock.error = nil }
        } message: { Text(clock.error ?? "") }
    }

    @ViewBuilder private func header(at now: Date) -> some View {
        let next = clock.alarms.compactMap { $0.next(after: now) }.min()
        VStack(spacing: 12) {
            Sunrise(title: "Next alarm", headline: next?.formatted(date: .omitted, time: .shortened) ?? "Rise and shine",
                    detail: next?.formatted(date: .abbreviated, time: .omitted) ?? "Build your wake-up routine")
            ForEach(clock.alarms.filter { $0.checkStart != nil }) { item in
                if item.canConfirm(at: now), let deadline = item.deferred {
                    Button("I’m awake · \(max(0, Int(deadline.timeIntervalSince(now))))s") { clock.confirm(item) }
                        .buttonStyle(.borderedProminent)
                } else if let start = item.checkStart, start > now {
                    Text("Wake-up check at \(start.formatted(date: .omitted, time: .standard))")
                }
            }
        }
    }

    private func alarmRow(_ item: Routine) -> some View {
        HStack {
            Button {
                var edit = item
                if edit.fixed != nil { edit.fixed = nil }
                draft = edit
            } label: {
                VStack(alignment: .leading, spacing: 4) {
                    Text((item.deferred ?? item.fixed ?? item.time).formatted(date: .omitted, time: .shortened))
                        .font(.title).foregroundStyle(.white)
                    Text(item.name + " · " + (item.days.isEmpty ? "Once" : item.days.sorted().map {
                        Calendar.current.shortWeekdaySymbols[$0-1]
                    }.joined(separator: " "))).font(.caption).foregroundStyle(.secondary)
                    Text(item.summary).font(.caption)
                }
            }.buttonStyle(.borderless)
            Spacer()
            Toggle(item.name, isOn: Binding(get: { item.enabled || item.deferred != nil }, set: { enabled in
                var edit = item
                edit.enabled = enabled
                if enabled { edit.fixed = nil }
                Task { _ = await clock.save(edit) }
            })).labelsHidden()
        }.padding(.vertical, 4)
    }

    private func quick(_ seconds: Int) {
        var item = Routine()
        let date = Date().addingTimeInterval(Double(seconds))
        item.name = seconds == 10 ? "Test alarm" : "Nap"
        item.fixed = date
        item.hour = Calendar.current.component(.hour, from: date)
        item.minute = Calendar.current.component(.minute, from: date)
        Task { _ = await clock.save(item) }
    }
}

struct Editor: View {
    @State var item: Routine
    @EnvironmentObject private var clock: Clock
    @Environment(\.dismiss) private var dismiss
    @State private var camera: Mission?
    @State private var practice = false
    @State private var error = ""
    @State private var confirmDelete = false
    @State private var addingMission = false
    @State private var adjustingGoals = false
    @State private var player: AVAudioPlayer?
    var body: some View {
        NavigationStack {
            Form {
                Section {
                    DatePicker("Time", selection: Binding(get: { item.time }, set: { date in
                        item.hour = Calendar.current.component(.hour, from: date)
                        item.minute = Calendar.current.component(.minute, from: date)
                    }), displayedComponents: .hourAndMinute).datePickerStyle(.wheel).labelsHidden()
                    TextField("Label", text: $item.name)
                    HStack {
                        ForEach([2,3,4,5,6,7,1], id: \.self) { day in
                            Button {
                                if item.days.contains(day) { item.days.remove(day) } else { item.days.insert(day) }
                            } label: {
                                Text(Calendar.current.veryShortWeekdaySymbols[day-1])
                                    .frame(maxWidth: .infinity, minHeight: 37)
                                    .background(item.days.contains(day) ? Color.gold : Color(white: 0.2), in: Capsule())
                                    .foregroundStyle(item.days.contains(day) ? .black : .white)
                            }.buttonStyle(.plain).accessibilityLabel(Calendar.current.weekdaySymbols[day-1])
                        }
                    }
                } footer: { Text(item.days.isEmpty ? "Rings once" : "Repeats on selected days") }
                missionSection
                options
                if clock.alarms.contains(where: { $0.id == item.id }) {
                    Button("Delete alarm", role: .destructive) { confirmDelete = true }
                }
            }
            .navigationTitle("Wake-up routine").navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .cancellationAction) { Button("Cancel") { dismiss() } }
                ToolbarItem(placement: .confirmationAction) {
                    Button("Save") { save(false) }.disabled(!item.valid || clock.saving)
                }
            }
            .confirmationDialog("Delete this alarm?", isPresented: $confirmDelete) {
                Button("Delete", role: .destructive) { save(true) }
            }
            .sheet(isPresented: $adjustingGoals) { GoalEditor(item: $item) }
            .sheet(isPresented: $addingMission) {
                NavigationStack {
                    List(Mission.allCases.filter { !item.missions.contains($0) }) { kind in
                        Button {
                            item.missions.append(kind)
                            addingMission = false
                        } label: {
                            Label {
                                VStack(alignment: .leading, spacing: 4) {
                                    Text(kind.rawValue).font(.headline).foregroundStyle(.primary)
                                    Text(kind.hint).font(.subheadline).foregroundStyle(.secondary)
                                }.padding(.vertical, 5)
                            } icon: { Image(systemName: kind.icon) }
                        }
                        .accessibilityLabel(kind.rawValue)
                        .accessibilityHint(kind.hint)
                    }
                    .navigationTitle("Choose a mission")
                    .navigationBarTitleDisplayMode(.inline)
                    .toolbar {
                        ToolbarItem(placement: .cancellationAction) {
                            Button("Cancel") { addingMission = false }
                        }
                    }
                }
            }
            .fullScreenCover(isPresented: $practice) { Challenge(item: item, preview: true) }
            .fullScreenCover(item: $camera) { kind in
                Camera(kind: kind) { result in
                    guard let result else { error = "Use better light or a clearer code."; return }
                    if kind == .barcode { item.code = result } else { item.scene = result }
                }
            }
            .alert("Daybreak", isPresented: Binding(get: { !error.isEmpty }, set: { if !$0 { error = "" } })) {
                Button("OK") { error = "" }
            } message: { Text(error) }
            .onDisappear { player?.stop() }
        }
    }

    private var missionSection: some View {
        Section("Missions · \(item.missions.count) of 5") {
            ForEach(item.missions) { kind in
                HStack {
                    Label(kind.rawValue, systemImage: kind.icon)
                    Spacer()
                    if kind.goalLimit > 1 {
                        Text(kind.goalLabel(item.target(kind))).font(.caption).foregroundStyle(.secondary)
                    }
                    if kind.camera {
                        let empty = kind == .barcode ? item.code.isEmpty : item.scene.isEmpty
                        Button(empty ? "Register" : "Retake") {
                            if UIImagePickerController.isSourceTypeAvailable(.camera) { camera = kind }
                            else { error = "Use an iPhone with a camera." }
                        }.buttonStyle(.borderless)
                    }
                    Button {
                        item.missions.removeAll { $0 == kind }
                        item.setGoal(kind, nil)
                    } label: { Image(systemName: "minus.circle") }.buttonStyle(.borderless)
                }
            }.onMove { item.missions.move(fromOffsets: $0, toOffset: $1) }
            if item.missions.count < 5 {
                Button { addingMission = true } label: {
                    Label("Add mission", systemImage: "plus")
                }
            }
            if item.missions.contains(.habit) {
                TextField("Your habit", text: Binding(get: { item.habit ?? "" }, set: { item.habit = $0 }))
            }
            if item.missions.contains(.type) { TextField("Typing phrase", text: $item.phrase) }
            Picker("Difficulty", selection: $item.level) {
                Text("Easy").tag(0)
                Text("Medium").tag(1)
                Text("Hard").tag(2)
            }
            if item.missions.contains(where: { $0.goalLimit > 1 }) {
                Button { adjustingGoals = true } label: {
                    Label("Mission goals", systemImage: "slider.horizontal.3")
                }
            }
            Button("Preview routine") { player?.stop(); practice = true }.disabled(!item.valid)
        }
    }

    private var options: some View {
        Section {
            Picker("Sound", selection: $item.tone) {
                ForEach(["first_light","pulse","chimes","ember","daylight","signal"], id: \.self) { tone in
                    Text(tone.replacingOccurrences(of: "_", with: " ").capitalized).tag(tone)
                }
            }.onChange(of: item.tone) { _, value in
                if let url = Bundle.main.url(forResource: value, withExtension: "wav") {
                    player = try? AVAudioPlayer(contentsOf: url)
                    player?.play()
                }
            }
            DisclosureGroup("Mission sound effects") {
                Toggle("Fade in over 30 seconds", isOn: Binding(get: { item.gradual == true }, set: { item.gradual = $0 }))
                Toggle("Switch to Ember after 40s", isOn: Binding(get: { item.escalate == true }, set: { item.escalate = $0 }))
                Toggle("Speak time and label each minute", isOn: Binding(get: { item.announce == true }, set: { item.announce = $0 }))
                Text("These effects begin when Daybreak opens. iOS controls the initial alert.").font(.footnote)
            }
            Picker("Snooze", selection: $item.snooze) {
                Text("Off").tag(0)
                ForEach(1...60, id: \.self) { n in Text("\(n) min").tag(n) }
            }.pickerStyle(.navigationLink)
            if item.snooze > 0 {
                Picker("Snooze limit", selection: Binding(get: { item.maximumSnoozes }, set: { item.snoozeLimit = $0 })) {
                    ForEach(1...10, id: \.self) { n in Text(String(n)).tag(n) }
                    Text("Unlimited").tag(0)
                }
            }
            Picker("Wake-up check", selection: $item.check) {
                ForEach([0,1,3,5,10], id: \.self) { n in Text(n == 0 ? "Off" : "\(n) min").tag(n) }
            }
            Toggle("Protect last 15 minutes", isOn: $item.guardEdits)
            Toggle("Enabled", isOn: $item.enabled)
        } footer: {
            Text("Open Missions on the iOS alert. After a wake-up check starts, confirm in Daybreak within 100 seconds or the alarm rings again. iOS controls the system Stop action.")
        }
    }

    private func save(_ remove: Bool) {
        Task {
            if item.name.trimmingCharacters(in: .whitespaces).isEmpty { item.name = "Morning" }
            if !remove && item.check > 0 {
                let granted = try? await UNUserNotificationCenter.current().requestAuthorization(options: [.alert,.sound])
                guard granted == true else { error = "Enable notifications for wake-up checks or switch the check off."; return }
            }
            if !item.missions.contains(.photo) { item.scene = "" }
            if !item.missions.contains(.barcode) { item.code = "" }
            if await clock.save(item, remove: remove) { dismiss() }
            else { error = clock.error ?? "Try again."; clock.error = nil }
        }
    }
}

private struct GoalEditor: View {
    @Binding var item: Routine
    @Environment(\.dismiss) private var dismiss

    var body: some View {
        NavigationStack {
            Form {
                Section {
                    ForEach(item.missions.filter { $0.goalLimit > 1 }) { kind in
                        Stepper(value: Binding(get: { item.target(kind) },
                                               set: { item.setGoal(kind, $0) }),
                                in: 1...kind.goalLimit) {
                            VStack(alignment: .leading, spacing: 4) {
                                Text(kind.rawValue).font(.headline)
                                Text(kind.goalLabel(item.target(kind)))
                                    .font(.subheadline.monospacedDigit())
                                    .foregroundStyle(item.goals?[kind.rawValue] == nil ? Color.secondary : Color.gold)
                            }
                            .padding(.vertical, 4)
                        }
                        .accessibilityIdentifier("goal-" + kind.rawValue)
                    }
                } footer: {
                    Text("Gold counts stay fixed when you change difficulty. Other counts follow the difficulty setting.")
                }
                Button("Use difficulty defaults") { item.goals = nil }
                    .disabled(item.goals?.isEmpty ?? true)
            }
            .navigationTitle("Mission goals")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar { ToolbarItem(placement: .confirmationAction) { Button("Done") { dismiss() } } }
        }
    }
}
