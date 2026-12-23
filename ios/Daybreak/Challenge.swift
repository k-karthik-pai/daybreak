import CoreMotion
import SwiftUI

struct Challenge: View {
    let item: Routine
    let preview: Bool
    @EnvironmentObject private var clock: Clock
    @Environment(\.dismiss) private var dismiss
    @State private var index = 0
    @State private var fallback = false
    @State private var done = false
    @State private var busy = false
    private var kind: Mission { fallback ? .math : item.missions[index] }
    var body: some View {
        NavigationStack {
            ScrollView {
                VStack(spacing: 24) {
                    Sunrise(title: preview ? "Practice" : item.name,
                            headline: done ? "Well done" : kind.rawValue,
                            detail: "Mission \(index + 1) of \(item.missions.count)")
                    if done {
                        Button("Done") { dismiss() }.buttonStyle(.borderedProminent).foregroundStyle(.black)
                    } else {
                        TaskCard(kind: kind, item: item, fallback: fallback,
                                 useMath: { fallback = true }, complete: advance)
                            .id("\(index)-\(fallback)")
                        if !preview && item.canSnooze {
                            Button(item.snoozeLabel) { finish(true) }
                                .buttonStyle(.bordered)
                        }
                    }
                }.padding()
            }
            .disabled(busy)
            .toolbar {
                if preview { Button("Close") { dismiss() } }
            }
        }
        .interactiveDismissDisabled(!preview)
        .onAppear { UIApplication.shared.isIdleTimerDisabled = !preview }
        .onDisappear { UIApplication.shared.isIdleTimerDisabled = false }
    }

    private func advance() {
        guard !busy else { return }
        if index + 1 < item.missions.count {
            index += 1
            fallback = false
        } else if preview { done = true }
        else { finish(false) }
    }

    private func finish(_ snooze: Bool) {
        busy = true
        Task {
            await clock.finish(snooze: snooze)
            busy = false
        }
    }
}

private struct TaskCard: View {
    let kind: Mission
    let item: Routine
    let fallback: Bool
    let useMath: () -> Void
    let complete: () -> Void
    @State private var answer = ""
    @State private var prompt = ""
    @State private var input = ""
    @State private var message = ""
    @State private var tiles = Set<Int>()
    @State private var selected = Set<Int>()
    @State private var showing = true
    @State private var round = 0
    @State private var progress = 0
    @State private var color = Mission.colors.randomElement() ?? "Blue"
    @State private var deadline = Date.now.addingTimeInterval(60)
    @State private var extensions = 0
    @State private var camera = false
    @State private var motion = CMMotionManager()
    @State private var counter = MovementCounter()
    @State private var finished = false
    private var level: Int { fallback ? max(1,item.level) : item.level }
    // A recovery challenge must stay manageable even if the main math goal is very large.
    private var target: Int { fallback ? kind.target(level) : item.target(kind) }

    var body: some View {
        VStack(spacing: 20) {
            Text(kind.hint).font(.headline)
            switch kind {
            case .math, .type:
                if kind == .math { Text("Problem \(progress + 1) of \(target)").foregroundStyle(.secondary) }
                if kind == .type && target > 1 {
                    Text("Phrase \(progress + 1) of \(target)").foregroundStyle(.secondary)
                }
                Text(prompt).font(.title).foregroundStyle(.gold)
                TextField("Your answer", text: $input)
                    .keyboardType(kind == .math ? .numberPad : .default)
                    .autocorrectionDisabled().textFieldStyle(.roundedBorder)
                    .onSubmit(check)
                Button("Check answer", action: check).buttonStyle(.borderedProminent).foregroundStyle(.black)
            case .memory:
                Text(showing ? "Memorize the pattern" : "Select the highlighted squares")
                LazyVGrid(columns: Array(repeating: GridItem(.flexible()), count: 3)) {
                    ForEach(0..<9) { n in
                        Button {
                            if !tiles.contains(n) {
                                message = "Try this pattern."
                                showing = true
                                round += 1
                            } else {
                                selected.insert(n)
                                if selected == tiles { succeed() }
                            }
                        } label: {
                            RoundedRectangle(cornerRadius: 16)
                                .fill((showing ? tiles : selected).contains(n) ? Color.gold : Color(white: 0.22))
                                .frame(height: 72)
                        }.disabled(showing).accessibilityLabel("Tile \(n+1)")
                    }
                }
            case .shake, .walk, .squat:
                Text("\(progress) / \(target)").font(.largeTitle.monospacedDigit())
                ProgressView(value: Double(progress), total: Double(target))
            case .photo, .barcode, .hunt:
                if kind == .hunt {
                    Text("Find something " + color.lowercased()).font(.title2.bold())
                    TimelineView(.periodic(from: .now, by: 1)) { time in
                        Text("\(max(0, Int(deadline.timeIntervalSince(time.date)))) seconds left")
                            .font(.headline.monospacedDigit())
                    }
                    HStack {
                        Button("Shuffle") { shuffle() }
                        Button("+10 seconds") {
                            deadline = max(deadline, Date()).addingTimeInterval(10)
                            extensions += 1
                        }.disabled(extensions >= 5)
                    }
                }
                Button("Open camera") {
                    if UIImagePickerController.isSourceTypeAvailable(.camera) { camera = true }
                    else { message = "Camera unavailable. You can switch to math." }
                }.buttonStyle(.borderedProminent).foregroundStyle(.black)
            case .habit:
                Text(item.habit ?? "Drink a glass of water").font(.title2)
                Button("Habit complete", action: succeed).buttonStyle(.borderedProminent).foregroundStyle(.black)
            case .tap:
                Button("I’m up", action: succeed).buttonStyle(.borderedProminent).foregroundStyle(.black)
            }
            if !message.isEmpty { Text(message).foregroundStyle(.orange) }
            if [.shake,.walk,.squat,.photo,.barcode,.hunt].contains(kind) {
                Button("Use math instead", action: useMath)
            }
        }
        .padding().background(.thinMaterial, in: RoundedRectangle(cornerRadius: 24))
        .fullScreenCover(isPresented: $camera) {
            Camera(kind: kind) { value in
                if kind == .hunt {
                    if Date() >= deadline { shuffle(); message = "Time’s up. Try the new color." }
                    else if value == color { succeed() }
                    else { message = "Fill the center with the requested color." }
                    return
                }
                let barcode = kind == .barcode
                if let value, Fingerprint.matches(barcode ? item.code : item.scene, value, barcode: barcode) {
                    succeed()
                } else { message = "No match. Check the light and framing." }
            }
        }
        .task(id: round) {
            switch kind {
            case .math, .type: question()
            case .memory:
                selected = []
                tiles = Set((0..<9).shuffled().prefix(target))
                try? await Task.sleep(for: .seconds(2.5))
                if !Task.isCancelled { showing = false }
            case .shake, .walk, .squat:
                guard motion.isAccelerometerAvailable else { message = "Motion unavailable."; return }
                motion.accelerometerUpdateInterval = 0.035
                motion.startAccelerometerUpdates(to: .main) { sample, _ in
                    guard let sample, !finished else { return }
                    let a = sample.acceleration
                    let g = sqrt(a.x*a.x + a.y*a.y + a.z*a.z)
                    if counter.sample(g, at: sample.timestamp, for: kind) {
                        progress += 1
                        if progress >= target { succeed() }
                    }
                }
            default: break
            }
        }
        .onDisappear { motion.stopAccelerometerUpdates() }
    }

    private func shuffle() {
        color = Mission.colors.filter { $0 != color }.randomElement() ?? "Blue"
        deadline = Date.now.addingTimeInterval(60)
        extensions = 0
        message = ""
    }

    private func succeed() {
        guard !finished else { return }
        finished = true
        motion.stopAccelerometerUpdates()
        complete()
    }

    private func question() {
        if kind == .type {
            prompt = item.phrase.trimmingCharacters(in: .whitespaces)
            answer = prompt
        } else {
            let a = Int.random(in: 2...[9,39,14][level])
            let b = Int.random(in: 2...[9,39,14][level])
            prompt = level == 2 ? "\(a) × \(b)" : "\(a) + \(b)"
            answer = String(level == 2 ? a * b : a + b)
        }
    }

    private func check() {
        guard !answer.isEmpty, input.trimmingCharacters(in: .whitespaces) == answer else {
            message = "Try again."
            return
        }
        progress += 1
        input = ""
        message = ""
        if progress >= target { succeed() } else { question() }
    }
}
