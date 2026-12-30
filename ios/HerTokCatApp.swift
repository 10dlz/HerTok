// Copyright (c) 2026 @dlz10.xyz (HerTok). Lightweight iOS Dancing Cat Stub.

import AVFoundation
import QuartzCore
import UIKit

@UIApplicationMain
final class AppDelegate: UIResponder, UIApplicationDelegate {
    var window: UIWindow?

    func application(
        _ application: UIApplication,
        didFinishLaunchingWithOptions launchOptions: [UIApplication.LaunchOptionsKey: Any]?
    ) -> Bool {
        let win = UIWindow(frame: UIScreen.main.bounds)
        win.backgroundColor = Palette.bgDeep
        win.tintColor = Palette.accent
        win.rootViewController = HerTokCatViewController()
        win.makeKeyAndVisible()
        self.window = win
        return true
    }
}

private enum Palette {
    static let bgDeep = UIColor(red: 0.043, green: 0.043, blue: 0.067, alpha: 1.0)
    static let bgTop = UIColor(red: 0.11, green: 0.075, blue: 0.21, alpha: 1.0)
    static let cardFill = UIColor(red: 0.12, green: 0.11, blue: 0.17, alpha: 0.78)
    static let cardStroke = UIColor(white: 1.0, alpha: 0.14)
    static let accent = UIColor(red: 0.65, green: 0.50, blue: 1.00, alpha: 1.0)
    static let accentSoft = UIColor(red: 0.55, green: 0.36, blue: 0.96, alpha: 0.28)
    static let mint = UIColor(red: 0.48, green: 0.92, blue: 0.76, alpha: 1.0)
    static let textPrimary = UIColor(white: 0.97, alpha: 1.0)
    static let textSecondary = UIColor(red: 0.72, green: 0.71, blue: 0.80, alpha: 1.0)
}

private enum DanceStyle: Int, CaseIterable {
    case groove = 0
    case jump = 1
    case flex = 2

    var title: String {
        switch self {
        case .groove: return "Кач"
        case .jump: return "Прыжки"
        case .flex: return "Флекс"
        }
    }
}

private final class CatSynthEngine {
    private var engine: AVAudioEngine?
    private var player: AVAudioPlayerNode?
    private var buffer: AVAudioPCMBuffer?
    private(set) var isPlaying = false

    func toggle() -> Bool {
        if isPlaying {
            stop()
            return false
        }
        return start()
    }

    func setPlaybackRate(_ rate: Float) {
        // Rebuilding the buffer keeps tempo crisp and glitch-free on older iPhones.
        guard isPlaying else { return }
        stop()
        _ = start(tempoMultiplier: rate)
    }

    func start(tempoMultiplier: Float = 1.0) -> Bool {
        do {
            let session = AVAudioSession.sharedInstance()
            try session.setCategory(.ambient, mode: .default, options: [.mixWithOthers])
            try session.setActive(true)

            let sampleRate = 22050.0
            guard let format = AVAudioFormat(standardFormatWithSampleRate: sampleRate, channels: 1) else {
                return false
            }

            let bpm = 120.0 * Double(max(0.6, min(1.8, tempoMultiplier)))
            let stepDur = 60.0 / bpm / 2.0 // eighth-note grid
            let totalSteps = 16
            let loopDur = stepDur * Double(totalSteps)
            let frameCount = AVAudioFrameCount(loopDur * sampleRate)

            guard let pcm = AVAudioPCMBuffer(pcmFormat: format, frameCapacity: frameCount),
                  let data = pcm.floatChannelData?[0] else {
                return false
            }
            pcm.frameLength = frameCount

            let leadHz: [Double] = [
                523.25, 0, 659.25, 783.99,
                659.25, 0, 880.00, 783.99,
                587.33, 0, 659.25, 783.99,
                659.25, 587.33, 523.25, 0
            ]
            let bassHz: [Double] = [
                130.81, 0, 130.81, 0,
                164.81, 0, 164.81, 0,
                146.83, 0, 146.83, 0,
                196.00, 0, 146.83, 0
            ]

            for i in 0..<Int(frameCount) {
                let t = Double(i) / sampleRate
                let stepIdx = min(totalSteps - 1, Int(t / stepDur))
                let localT = t - Double(stepIdx) * stepDur
                var sample = 0.0

                // Soft punchy kick on quarter beats (steps 0, 2, 4, ...)
                if stepIdx % 2 == 0 && localT < 0.14 {
                    let f = 135.0 * exp(-localT * 19.0) + 46.0
                    let env = exp(-localT * 24.0)
                    sample += sin(2.0 * Double.pi * f * localT) * env * 0.28
                }

                // Crisp hi-hat tick on off-beats
                if stepIdx % 2 == 1 && localT < 0.045 {
                    let env = exp(-localT * 75.0)
                    let pseudoNoise = sin(localT * 19430.0) * cos(localT * 7310.0)
                    sample += pseudoNoise * env * 0.07
                }

                // Warm bass
                let bFreq = bassHz[stepIdx]
                if bFreq > 0.0 {
                    let env = exp(-localT * 8.5)
                    sample += sin(2.0 * Double.pi * bFreq * t) * env * 0.16
                }

                // Cozy chiptune bell melody
                let mFreq = leadHz[stepIdx]
                if mFreq > 0.0 {
                    let env = min(1.0, localT * 180.0) * exp(-localT * 10.5)
                    let tone = sin(2.0 * Double.pi * mFreq * t)
                        + 0.32 * sin(2.0 * Double.pi * mFreq * 2.0 * t)
                    sample += tone * env * 0.13
                }

                // Smooth micro-fade at loop edges to avoid clicks
                let edgeFade = min(1.0, min(t * 200.0, (loopDur - t) * 200.0))
                data[i] = Float(max(-0.85, min(0.85, sample * edgeFade)))
            }

            let eng = AVAudioEngine()
            let node = AVAudioPlayerNode()
            eng.attach(node)
            eng.connect(node, to: eng.mainMixerNode, format: format)
            try eng.start()
            node.scheduleBuffer(pcm, at: nil, options: .loops, completionHandler: nil)
            node.play()

            self.engine = eng
            self.player = node
            self.buffer = pcm
            self.isPlaying = true
            return true
        } catch {
            NSLog("[HerTokiOS] Audio start skipped: %@", String(describing: error))
            stop()
            return false
        }
    }

    func stop() {
        player?.stop()
        engine?.stop()
        player = nil
        engine = nil
        buffer = nil
        isPlaying = false
    }
}

private final class DisplayLinkProxy: NSObject {
    weak var target: HerTokCatViewController?
    init(target: HerTokCatViewController) {
        self.target = target
    }
    @objc func tick(_ link: CADisplayLink) {
        target?.stepAnimation(link)
    }
}

private final class GradientBgView: UIView {
    override class var layerClass: AnyClass { CAGradientLayer.self }
    override init(frame: CGRect) {
        super.init(frame: frame)
        if let gl = layer as? CAGradientLayer {
            gl.colors = [
                Palette.bgTop.cgColor,
                Palette.bgDeep.cgColor,
                UIColor(red: 0.06, green: 0.04, blue: 0.12, alpha: 1.0).cgColor
            ]
            gl.locations = [0.0, 0.56, 1.0]
            gl.startPoint = CGPoint(x: 0.5, y: 0.0)
            gl.endPoint = CGPoint(x: 0.5, y: 1.0)
        }
    }
    required init?(coder: NSCoder) { nil }
}

final class HerTokCatViewController: UIViewController {
    private let catNames = ["cat_0", "cat_1", "cat_2", "cat_3"]
    private let catLabels = ["Музыка", "HerTok", "Призрак", "Радуга"]
    private let speedSteps: [CGFloat] = [1.0, 1.35, 0.75]
    private let catQuotes = [
        "мур~",
        "танцую!",
        "HerTok на базе",
        "мяу!",
        "где 16 ГБ?",
        "флексим",
        "@dlzher"
    ]

    private let bgView = GradientBgView()
    private let auraView = UIView()
    private let stageShadow = UIView()
    private let catContainer = UIView()
    private let catImageView = UIImageView()
    private let speechLabel = UILabel()
    private let tapCountLabel = UILabel()
    private let eqStack = UIStackView()
    private var eqBars: [UIView] = []
    private var eqBarHeights: [NSLayoutConstraint] = []

    private var catButtons: [UIButton] = []
    private let danceBtn = UIButton(type: .system)
    private let speedBtn = UIButton(type: .system)
    private let soundBtn = UIButton(type: .system)

    private var selectedCatIndex = 0
    private var danceStyle: DanceStyle = .groove
    private var speedIndex = 0
    private var tapCount = 0

    private let synth = CatSynthEngine()
    private var displayLink: CADisplayLink?
    private var animTime: CFTimeInterval = 0
    private var lastFrameTs: CFTimeInterval = 0
    private var spinExtraAngle: CGFloat = 0
    private var burstImpulse: CGFloat = 0
    private var lastBeatInt = -1
    private var quoteIdx = 0
    private var isDragging = false
    private var dragOffset = CGPoint.zero

    override var preferredStatusBarStyle: UIStatusBarStyle { .lightContent }

    override func viewDidLoad() {
        super.viewDidLoad()
        setupBackground()
        setupTopHeader()
        setupDanceStage()
        setupBottomControls()
        updateCatSprite(animated: false)
        updateControlTitles()
    }

    override func viewDidAppear(_ animated: Bool) {
        super.viewDidAppear(animated)
        startDisplayLink()
    }

    override func viewWillDisappear(_ animated: Bool) {
        super.viewWillDisappear(animated)
        displayLink?.invalidate()
        displayLink = nil
    }

    deinit {
        displayLink?.invalidate()
        synth.stop()
    }

    private func setupBackground() {
        bgView.translatesAutoresizingMaskIntoConstraints = false
        view.addSubview(bgView)
        NSLayoutConstraint.activate([
            bgView.topAnchor.constraint(equalTo: view.topAnchor),
            bgView.leadingAnchor.constraint(equalTo: view.leadingAnchor),
            bgView.trailingAnchor.constraint(equalTo: view.trailingAnchor),
            bgView.bottomAnchor.constraint(equalTo: view.bottomAnchor)
        ])

        auraView.translatesAutoresizingMaskIntoConstraints = false
        auraView.backgroundColor = Palette.accentSoft
        auraView.layer.cornerRadius = 125
        auraView.isUserInteractionEnabled = false
        view.addSubview(auraView)
        NSLayoutConstraint.activate([
            auraView.centerXAnchor.constraint(equalTo: view.centerXAnchor),
            auraView.centerYAnchor.constraint(equalTo: view.centerYAnchor, constant: -36),
            auraView.widthAnchor.constraint(equalToConstant: 250),
            auraView.heightAnchor.constraint(equalToConstant: 250)
        ])
    }

    private func makeGlassContainer(radius: CGFloat) -> UIView {
        let holder = UIView()
        holder.translatesAutoresizingMaskIntoConstraints = false
        holder.layer.cornerRadius = radius
        holder.layer.borderWidth = 1
        holder.layer.borderColor = Palette.cardStroke.cgColor
        holder.clipsToBounds = true

        let effect: UIBlurEffect
        if #available(iOS 13.0, *) {
            effect = UIBlurEffect(style: .systemChromeMaterialDark)
        } else {
            effect = UIBlurEffect(style: .dark)
        }
        let blur = UIVisualEffectView(effect: effect)
        blur.translatesAutoresizingMaskIntoConstraints = false
        blur.isUserInteractionEnabled = false
        holder.addSubview(blur)
        NSLayoutConstraint.activate([
            blur.topAnchor.constraint(equalTo: holder.topAnchor),
            blur.leadingAnchor.constraint(equalTo: holder.leadingAnchor),
            blur.trailingAnchor.constraint(equalTo: holder.trailingAnchor),
            blur.bottomAnchor.constraint(equalTo: holder.bottomAnchor)
        ])
        return holder
    }

    private func setupTopHeader() {
        let pill = makeGlassContainer(radius: 18)
        view.addSubview(pill)

        let dot = UIView()
        dot.translatesAutoresizingMaskIntoConstraints = false
        dot.backgroundColor = Palette.mint
        dot.layer.cornerRadius = 4

        let title = UILabel()
        title.translatesAutoresizingMaskIntoConstraints = false
        title.text = "HerTok iOS"
        title.font = UIFont.systemFont(ofSize: 15, weight: .bold)
        title.textColor = Palette.textPrimary

        let badge = UILabel()
        badge.translatesAutoresizingMaskIntoConstraints = false
        badge.text = "котик-заглушка"
        badge.font = UIFont.systemFont(ofSize: 12, weight: .medium)
        badge.textColor = Palette.accent

        let row = UIStackView(arrangedSubviews: [dot, title, badge])
        row.translatesAutoresizingMaskIntoConstraints = false
        row.axis = .horizontal
        row.alignment = .center
        row.spacing = 7
        pill.addSubview(row)

        tapCountLabel.translatesAutoresizingMaskIntoConstraints = false
        tapCountLabel.text = "Тапни или потяни котика"
        tapCountLabel.font = UIFont.systemFont(ofSize: 12, weight: .medium)
        tapCountLabel.textColor = Palette.textSecondary
        tapCountLabel.textAlignment = .center
        view.addSubview(tapCountLabel)

        let safe = view.safeAreaLayoutGuide
        NSLayoutConstraint.activate([
            dot.widthAnchor.constraint(equalToConstant: 8),
            dot.heightAnchor.constraint(equalToConstant: 8),
            row.topAnchor.constraint(equalTo: pill.topAnchor, constant: 8),
            row.bottomAnchor.constraint(equalTo: pill.bottomAnchor, constant: -8),
            row.leadingAnchor.constraint(equalTo: pill.leadingAnchor, constant: 14),
            row.trailingAnchor.constraint(equalTo: pill.trailingAnchor, constant: -14),

            pill.topAnchor.constraint(equalTo: safe.topAnchor, constant: 12),
            pill.centerXAnchor.constraint(equalTo: view.centerXAnchor),

            tapCountLabel.topAnchor.constraint(equalTo: pill.bottomAnchor, constant: 8),
            tapCountLabel.leadingAnchor.constraint(equalTo: view.leadingAnchor, constant: 16),
            tapCountLabel.trailingAnchor.constraint(equalTo: view.trailingAnchor, constant: -16)
        ])
    }

    private func setupDanceStage() {
        stageShadow.translatesAutoresizingMaskIntoConstraints = false
        stageShadow.backgroundColor = UIColor.black.withAlphaComponent(0.55)
        stageShadow.layer.cornerRadius = 12
        view.addSubview(stageShadow)

        catContainer.translatesAutoresizingMaskIntoConstraints = false
        catContainer.isUserInteractionEnabled = true
        view.addSubview(catContainer)

        catImageView.translatesAutoresizingMaskIntoConstraints = false
        catImageView.contentMode = .scaleAspectFit
        catContainer.addSubview(catImageView)

        speechLabel.translatesAutoresizingMaskIntoConstraints = false
        speechLabel.backgroundColor = UIColor(red: 0.16, green: 0.13, blue: 0.28, alpha: 0.94)
        speechLabel.textColor = Palette.textPrimary
        speechLabel.font = UIFont.systemFont(ofSize: 13, weight: .bold)
        speechLabel.textAlignment = .center
        speechLabel.layer.cornerRadius = 13
        speechLabel.layer.borderWidth = 1
        speechLabel.layer.borderColor = Palette.accent.withAlphaComponent(0.6).cgColor
        speechLabel.clipsToBounds = true
        speechLabel.alpha = 0
        view.addSubview(speechLabel)

        let catSize: CGFloat = min(215, UIScreen.main.bounds.width * 0.56)
        NSLayoutConstraint.activate([
            catContainer.centerXAnchor.constraint(equalTo: view.centerXAnchor),
            catContainer.centerYAnchor.constraint(equalTo: view.centerYAnchor, constant: -44),
            catContainer.widthAnchor.constraint(equalToConstant: catSize),
            catContainer.heightAnchor.constraint(equalToConstant: catSize),

            catImageView.topAnchor.constraint(equalTo: catContainer.topAnchor),
            catImageView.bottomAnchor.constraint(equalTo: catContainer.bottomAnchor),
            catImageView.leadingAnchor.constraint(equalTo: catContainer.leadingAnchor),
            catImageView.trailingAnchor.constraint(equalTo: catContainer.trailingAnchor),

            stageShadow.centerXAnchor.constraint(equalTo: catContainer.centerXAnchor),
            stageShadow.topAnchor.constraint(equalTo: catContainer.bottomAnchor, constant: -8),
            stageShadow.widthAnchor.constraint(equalToConstant: catSize * 0.68),
            stageShadow.heightAnchor.constraint(equalToConstant: 20),

            speechLabel.centerXAnchor.constraint(equalTo: catContainer.centerXAnchor),
            speechLabel.bottomAnchor.constraint(equalTo: catContainer.topAnchor, constant: -6),
            speechLabel.widthAnchor.constraint(greaterThanOrEqualToConstant: 96),
            speechLabel.heightAnchor.constraint(equalToConstant: 28)
        ])

        let tap = UITapGestureRecognizer(target: self, action: #selector(handleCatTap))
        catContainer.addGestureRecognizer(tap)

        let pan = UIPanGestureRecognizer(target: self, action: #selector(handleCatPan(_:)))
        catContainer.addGestureRecognizer(pan)

        // Subtle animated equalizer above bottom dock
        eqStack.translatesAutoresizingMaskIntoConstraints = false
        eqStack.axis = .horizontal
        eqStack.alignment = .bottom
        eqStack.distribution = .equalSpacing
        eqStack.spacing = 4
        eqStack.isUserInteractionEnabled = false
        view.addSubview(eqStack)

        for _ in 0..<18 {
            let bar = UIView()
            bar.translatesAutoresizingMaskIntoConstraints = false
            bar.backgroundColor = Palette.accent.withAlphaComponent(0.55)
            bar.layer.cornerRadius = 2.5
            let hC = bar.heightAnchor.constraint(equalToConstant: 8)
            NSLayoutConstraint.activate([
                bar.widthAnchor.constraint(equalToConstant: 5),
                hC
            ])
            eqBars.append(bar)
            eqBarHeights.append(hC)
            eqStack.addArrangedSubview(bar)
        }

        NSLayoutConstraint.activate([
            eqStack.centerXAnchor.constraint(equalTo: view.centerXAnchor),
            eqStack.topAnchor.constraint(equalTo: stageShadow.bottomAnchor, constant: 14),
            eqStack.heightAnchor.constraint(equalToConstant: 36)
        ])
    }

    private func setupBottomControls() {
        let safe = view.safeAreaLayoutGuide
        let dock = makeGlassContainer(radius: 22)
        view.addSubview(dock)

        let catRow = UIStackView()
        catRow.translatesAutoresizingMaskIntoConstraints = false
        catRow.axis = .horizontal
        catRow.distribution = .fillEqually
        catRow.spacing = 6

        for (idx, label) in catLabels.enumerated() {
            let btn = UIButton(type: .system)
            btn.tag = idx
            btn.setTitle(label, for: .normal)
            btn.titleLabel?.font = UIFont.systemFont(ofSize: 12, weight: .semibold)
            btn.titleLabel?.adjustsFontSizeToFitWidth = true
            btn.titleLabel?.minimumScaleFactor = 0.75
            btn.layer.cornerRadius = 12
            btn.contentEdgeInsets = UIEdgeInsets(top: 7, left: 4, bottom: 7, right: 4)
            btn.addTarget(self, action: #selector(handleCatPick(_:)), for: .touchUpInside)
            catButtons.append(btn)
            catRow.addArrangedSubview(btn)
        }

        let actionRow = UIStackView()
        actionRow.translatesAutoresizingMaskIntoConstraints = false
        actionRow.axis = .horizontal
        actionRow.distribution = .fillEqually
        actionRow.spacing = 6

        for btn in [danceBtn, speedBtn, soundBtn] {
            btn.backgroundColor = UIColor.white.withAlphaComponent(0.08)
            btn.setTitleColor(Palette.textPrimary, for: .normal)
            btn.titleLabel?.font = UIFont.systemFont(ofSize: 12.5, weight: .semibold)
            btn.titleLabel?.adjustsFontSizeToFitWidth = true
            btn.titleLabel?.minimumScaleFactor = 0.75
            btn.layer.cornerRadius = 12
            btn.contentEdgeInsets = UIEdgeInsets(top: 9, left: 6, bottom: 9, right: 6)
            actionRow.addArrangedSubview(btn)
        }
        danceBtn.addTarget(self, action: #selector(handleDanceCycle), for: .touchUpInside)
        speedBtn.addTarget(self, action: #selector(handleSpeedCycle), for: .touchUpInside)
        soundBtn.addTarget(self, action: #selector(handleSoundToggle), for: .touchUpInside)

        let linksRow = UIStackView()
        linksRow.translatesAutoresizingMaskIntoConstraints = false
        linksRow.axis = .horizontal
        linksRow.distribution = .fillEqually
        linksRow.spacing = 6

        let tgBtn = makeLinkButton(title: "Telegram @HerT0k", tag: 1)
        let siteBtn = makeLinkButton(title: "HerStore.fun", tag: 2)
        linksRow.addArrangedSubview(tgBtn)
        linksRow.addArrangedSubview(siteBtn)

        let vStack = UIStackView(arrangedSubviews: [catRow, actionRow, linksRow])
        vStack.translatesAutoresizingMaskIntoConstraints = false
        vStack.axis = .vertical
        vStack.spacing = 8
        dock.addSubview(vStack)

        NSLayoutConstraint.activate([
            dock.leadingAnchor.constraint(equalTo: view.leadingAnchor, constant: 14),
            dock.trailingAnchor.constraint(equalTo: view.trailingAnchor, constant: -14),
            dock.bottomAnchor.constraint(equalTo: safe.bottomAnchor, constant: -10),

            vStack.topAnchor.constraint(equalTo: dock.topAnchor, constant: 12),
            vStack.leadingAnchor.constraint(equalTo: dock.leadingAnchor, constant: 12),
            vStack.trailingAnchor.constraint(equalTo: dock.trailingAnchor, constant: -12),
            vStack.bottomAnchor.constraint(equalTo: dock.bottomAnchor, constant: -12)
        ])
    }

    private func makeLinkButton(title: String, tag: Int) -> UIButton {
        let btn = UIButton(type: .system)
        btn.tag = tag
        btn.setTitle(title, for: .normal)
        btn.setTitleColor(Palette.textSecondary, for: .normal)
        btn.backgroundColor = UIColor.white.withAlphaComponent(0.04)
        btn.titleLabel?.font = UIFont.systemFont(ofSize: 11.5, weight: .medium)
        btn.titleLabel?.adjustsFontSizeToFitWidth = true
        btn.layer.cornerRadius = 10
        btn.contentEdgeInsets = UIEdgeInsets(top: 7, left: 6, bottom: 7, right: 6)
        btn.addTarget(self, action: #selector(handleLinkTap(_:)), for: .touchUpInside)
        return btn
    }

    private func startDisplayLink() {
        displayLink?.invalidate()
        lastFrameTs = CACurrentMediaTime()
        let link = CADisplayLink(target: DisplayLinkProxy(target: self), selector: #selector(DisplayLinkProxy.tick(_:)))
        link.add(to: .main, forMode: .common)
        displayLink = link
    }

    fileprivate func stepAnimation(_ link: CADisplayLink) {
        let now = link.timestamp
        let dt = min(0.05, max(0.0, now - lastFrameTs))
        lastFrameTs = now

        let spd = Double(speedSteps[speedIndex])
        animTime += dt * spd * 2.0 * Double.pi // 1.0 Hz primary beat (120 BPM half-cycle feel)
        spinExtraAngle *= CGFloat(pow(0.015, dt))
        burstImpulse *= CGFloat(pow(0.02, dt))

        if abs(spinExtraAngle) < 0.002 { spinExtraAngle = 0 }
        if burstImpulse < 0.002 { burstImpulse = 0 }

        // Spawn floating note on each beat peak
        let beatNum = Int(animTime / Double.pi)
        if beatNum != lastBeatInt {
            lastBeatInt = beatNum
            if !isDragging {
                spawnNoteSparkle(burst: false)
            }
        }

        // Compute dancing motion according to DanceStyle
        let s1 = CGFloat(sin(animTime))
        let s2 = CGFloat(sin(animTime * 2.0))
        let hopWave = CGFloat(abs(sin(animTime)))

        var tx: CGFloat = 0
        var ty: CGFloat = 0
        var rot: CGFloat = 0
        var sx: CGFloat = 1
        var sy: CGFloat = 1

        switch danceStyle {
        case .groove:
            tx = s1 * 14
            ty = -hopWave * 22
            rot = s1 * 0.16
            let squash = 1.0 - hopWave * 0.08 + CGFloat(cos(animTime * 2.0)) * 0.05
            sx = 2.0 - squash
            sy = squash
        case .jump:
            tx = s1 * 24
            ty = -pow(hopWave, 0.72) * 58
            rot = s1 * 0.22
            let air = hopWave
            sx = 1.0 - air * 0.10 + (1.0 - air) * 0.10
            sy = 1.0 + air * 0.12 - (1.0 - air) * 0.10
        case .flex:
            tx = s1 * 32
            ty = -abs(CGFloat(sin(animTime * 1.5))) * 36
            rot = s2 * 0.24
            let flip: CGFloat = sin(animTime * 0.5) >= 0 ? 1.0 : -1.0
            sx = flip * (1.0 + CGFloat(cos(animTime * 2.0)) * 0.09)
            sy = 1.0 - CGFloat(cos(animTime * 2.0)) * 0.09
        }

        if !isDragging {
            let boost = 1.0 + burstImpulse * 0.16
            var tr = CGAffineTransform.identity
            tr = tr.translatedBy(x: dragOffset.x + tx, y: dragOffset.y + ty - burstImpulse * 26)
            tr = tr.rotated(by: rot + spinExtraAngle)
            tr = tr.scaledBy(x: sx * boost, y: sy * boost)
            catContainer.transform = tr
        }

        // Dynamic floor shadow & aura pulse
        let heightFactor = max(0.35, min(1.0, 1.0 + ty / 95.0))
        stageShadow.transform = CGAffineTransform(scaleX: heightFactor, y: heightFactor)
        stageShadow.alpha = 0.25 + 0.45 * heightFactor

        let auraScale = 0.92 + 0.14 * hopWave + burstImpulse * 0.18
        auraView.transform = CGAffineTransform(scaleX: auraScale, y: auraScale)
        auraView.alpha = 0.65 + 0.35 * hopWave

        // Animated equalizer bars
        for i in 0..<eqBars.count {
            let wave = 0.5 + 0.5 * sin(animTime * 2.2 + Double(i) * 0.52)
            let h = 6.0 + wave * (synth.isPlaying ? 28.0 : 18.0) + Double(burstImpulse) * 10.0
            eqBarHeights[i].constant = CGFloat(h)
            eqBars[i].alpha = synth.isPlaying ? 0.92 : 0.45
        }
    }

    private func spawnNoteSparkle(burst: Bool) {
        let count = burst ? 6 : 1
        for i in 0..<count {
            let size: CGFloat = burst ? 22 : 18
            let layer = CAShapeLayer()
            let path = UIBezierPath()

            // Crisp vector eighth-note path (fits any iOS version cleanly)
            path.addArc(
                withCenter: CGPoint(x: size * 0.34, y: size * 0.74),
                radius: size * 0.18,
                startAngle: 0,
                endAngle: CGFloat.pi * 2,
                clockwise: true
            )
            path.move(to: CGPoint(x: size * 0.50, y: size * 0.72))
            path.addLine(to: CGPoint(x: size * 0.50, y: size * 0.16))
            path.addCurve(
                to: CGPoint(x: size * 0.86, y: size * 0.40),
                controlPoint1: CGPoint(x: size * 0.74, y: size * 0.18),
                controlPoint2: CGPoint(x: size * 0.86, y: size * 0.28)
            )

            layer.path = path.cgPath
            layer.fillColor = (i % 2 == 0 ? Palette.accent : Palette.mint).cgColor
            layer.strokeColor = (i % 2 == 0 ? Palette.accent : Palette.mint).cgColor
            layer.lineWidth = 2.0
            layer.lineCap = .round

            let baseCenter = catContainer.center
            let rx = burst
                ? CGFloat(cos(Double(i) / Double(count) * Double.pi * 2.0)) * 55.0
                : CGFloat.random(in: -75...75)
            let ry = burst ? CGFloat.random(in: -45...15) : CGFloat.random(in: -80...(-25))
            layer.frame = CGRect(x: baseCenter.x + rx - size / 2, y: baseCenter.y + ry - size / 2, width: size, height: size)
            view.layer.addSublayer(layer)

            let rise = CABasicAnimation(keyPath: "position.y")
            rise.fromValue = layer.position.y
            rise.toValue = layer.position.y - CGFloat.random(in: 55...95)

            let sway = CABasicAnimation(keyPath: "position.x")
            sway.fromValue = layer.position.x
            sway.toValue = layer.position.x + CGFloat.random(in: -26...26)

            let fade = CAKeyframeAnimation(keyPath: "opacity")
            fade.values = [0.0, 0.95, 0.0]
            fade.keyTimes = [0.0, 0.25, 1.0]

            let group = CAAnimationGroup()
            group.animations = [rise, sway, fade]
            group.duration = burst ? 0.95 : 1.35
            group.isRemovedOnCompletion = true
            CATransaction.begin()
            CATransaction.setCompletionBlock { layer.removeFromSuperlayer() }
            layer.add(group, forKey: "floatNote")
            CATransaction.commit()
        }
    }

    private func showQuote(_ text: String) {
        speechLabel.text = "  \(text)  "
        speechLabel.layer.removeAllAnimations()
        speechLabel.alpha = 0
        speechLabel.transform = CGAffineTransform(scaleX: 0.78, y: 0.78)
        UIView.animate(
            withDuration: 0.24,
            delay: 0,
            usingSpringWithDamping: 0.62,
            initialSpringVelocity: 0.8,
            options: [],
            animations: {
                self.speechLabel.alpha = 1
                self.speechLabel.transform = .identity
            },
            completion: { _ in
                UIView.animate(
                    withDuration: 0.28,
                    delay: 1.05,
                    options: [],
                    animations: {
                        self.speechLabel.alpha = 0
                    },
                    completion: nil
                )
            }
        )
    }

    @objc private func handleCatTap() {
        tapCount += 1
        tapCountLabel.text = "Поглажено раз: \(tapCount)"
        spinExtraAngle += CGFloat.pi * 2.0
        burstImpulse = 1.0

        let haptic = UIImpactFeedbackGenerator(style: .medium)
        haptic.impactOccurred()

        let word = catQuotes[quoteIdx % catQuotes.count]
        quoteIdx += 1
        showQuote(word)
        spawnNoteSparkle(burst: true)
    }

    @objc private func handleCatPan(_ pan: UIPanGestureRecognizer) {
        let tr = pan.translation(in: view)
        switch pan.state {
        case .began, .changed:
            isDragging = true
            dragOffset = tr
            catContainer.transform = CGAffineTransform(translationX: tr.x, y: tr.y)
                .rotated(by: max(-0.45, min(0.45, tr.x / 180.0)))
                .scaledBy(x: 1.06, y: 0.94)
        default:
            isDragging = false
            dragOffset = .zero
            burstImpulse = 0.8
            UIView.animate(
                withDuration: 0.45,
                delay: 0,
                usingSpringWithDamping: 0.52,
                initialSpringVelocity: 0.9,
                options: [.allowUserInteraction],
                animations: {
                    self.catContainer.transform = .identity
                },
                completion: nil
            )
            showQuote("уии!")
        }
    }

    @objc private func handleCatPick(_ sender: UIButton) {
        selectedCatIndex = sender.tag % catNames.count
        updateCatSprite(animated: true)
        showQuote(catLabels[selectedCatIndex])
    }

    @objc private func handleDanceCycle() {
        let next = (danceStyle.rawValue + 1) % DanceStyle.allCases.count
        danceStyle = DanceStyle(rawValue: next) ?? .groove
        burstImpulse = 0.9
        updateControlTitles()
        showQuote(danceStyle.title)
    }

    @objc private func handleSpeedCycle() {
        speedIndex = (speedIndex + 1) % speedSteps.count
        synth.setPlaybackRate(Float(speedSteps[speedIndex]))
        updateControlTitles()
    }

    @objc private func handleSoundToggle() {
        _ = synth.toggle()
        updateControlTitles()
        showQuote(synth.isPlaying ? "бит вкл!" : "тишина")
    }

    @objc private func handleLinkTap(_ sender: UIButton) {
        let urlString = sender.tag == 1 ? "https://t.me/HerT0k" : "https://herstore.fun/hertok/"
        if let url = URL(string: urlString) {
            UIApplication.shared.open(url, options: [:], completionHandler: nil)
        }
    }

    private func updateCatSprite(animated: Bool) {
        let name = catNames[selectedCatIndex]
        catImageView.image = UIImage(named: name)
        for (i, btn) in catButtons.enumerated() {
            let active = (i == selectedCatIndex)
            btn.backgroundColor = active ? Palette.accent : UIColor.white.withAlphaComponent(0.08)
            btn.setTitleColor(active ? UIColor(red: 0.08, green: 0.04, blue: 0.16, alpha: 1.0) : Palette.textPrimary, for: .normal)
        }
        if animated {
            burstImpulse = 0.85
            spawnNoteSparkle(burst: true)
        }
    }

    private func updateControlTitles() {
        danceBtn.setTitle("Танец: \(danceStyle.title)", for: .normal)
        let spd = speedSteps[speedIndex]
        let spdLabel = spd == 1.0 ? "1x" : String(format: "%.2gx", Double(spd))
        speedBtn.setTitle("Темп: \(spdLabel)", for: .normal)
        soundBtn.setTitle(synth.isPlaying ? "Бит: Вкл" : "Бит: Выкл", for: .normal)
        soundBtn.backgroundColor = synth.isPlaying
            ? Palette.mint.withAlphaComponent(0.24)
            : UIColor.white.withAlphaComponent(0.08)
    }
}
