//
//  TranslationBridgeMac.swift
//  Runner
//
//  Apple 系统翻译（`Translation` 框架）的 Flutter 桥：`rossi/apple_translation`。
//
//  为什么在 Swift 侧而不是 Rust：这个框架只有 Swift / ObjC 绑定，从 Rust 调它要么自己包
//  ObjC 桥要么引 `objc2`；本仓在 Apple 侧已有同形态先例（`com.breeze.macos/activity`、
//  `GpuPresentBridgeMac`）。
//
//  `status` 供界面展示；实际翻译以会话结果和 TranslationError 为准。
//  macOS 26+ 的 `installedSource` 会话只能使用已安装的资源，不会弹出下载授权。
//  保持一次调用翻译整批文本，避免逐条创建会话。
//
import Cocoa
import FlutterMacOS
import Translation

class TranslationBridgeMac: NSObject {
    static let channelName = "rossi/apple_translation"

    override init() {
        super.init()
    }

    func install(on messenger: FlutterBinaryMessenger) {
        let channel = FlutterMethodChannel(name: TranslationBridgeMac.channelName, binaryMessenger: messenger)
        channel.setMethodCallHandler { [weak self] (call: FlutterMethodCall, result: @escaping FlutterResult) in
            self?.handle(call, result: result)
        }
    }

    private func handle(_ call: FlutterMethodCall, result: @escaping FlutterResult) {
        let args = call.arguments as? [String: Any] ?? [:]
        let source = (args["source"] as? String) ?? "ja"
        let target = (args["target"] as? String) ?? "zh-Hans"
        switch call.method {
        case "status":
            status(source: source, target: target, result: result)
        case "translate":
            guard let texts = args["texts"] as? [String] else {
                result(FlutterError(code: "args", message: "translate 需要 texts: [String]", details: nil))
                return
            }
            translate(source: source, target: target, texts: texts, result: result)
        default:
            result(FlutterMethodNotImplemented)
        }
    }

    /// 语言对状态。**非 macOS 15 一律 `unavailable`**，不要回 `unsupported` ——
    /// 后者意思是「系统认识这个语言对但翻不了」，会让人去翻设置里根本不存在的开关。
    private func status(source: String, target: String, result: @escaping FlutterResult) {
        guard #available(macOS 15.0, *) else {
            reply(["status": "unavailable"], result)
            return
        }
        let ja = Locale.Language(identifier: source)
        let zh = Locale.Language(identifier: target)
        Task {
            let s = await LanguageAvailability().status(from: ja, to: zh)
            let name: String
            switch s {
            case .installed: name = "installed"
            case .supported: name = "supported"
            case .unsupported: name = "unsupported"
            @unknown default: name = "unsupported"
            }
            reply(["status": name], result)
        }
    }

    private func translate(source: String, target: String, texts: [String], result: @escaping FlutterResult) {
        // macOS 26 才有 `init(installedSource:target:)`；更早的系统上这条路根本不存在。
        guard #available(macOS 26.0, *) else {
            result(FlutterError(code: "unavailable", message: "系统翻译需要 macOS 26 及以上（当前系统没有这个 API）", details: nil))
            return
        }
        let src = Locale.Language(identifier: source)
        let dst = Locale.Language(identifier: target)
        let session = TranslationSession(installedSource: src, target: dst)
        Task {
            do {
                let responses = try await session.translations(
                    from: texts.map { TranslationSession.Request(sourceText: $0) }
                )
                // 条数必须等长：Dart 侧按块下标回填，少一条就整页串行（那边也有硬校验，两边都要有）。
                reply(["texts": responses.map { $0.targetText }], result)
            } catch {
                let code: String
                switch error {
                case TranslationError.notInstalled:
                    code = "notInstalled"
                case TranslationError.unsupportedSourceLanguage,
                     TranslationError.unsupportedTargetLanguage,
                     TranslationError.unsupportedLanguagePairing:
                    code = "unsupported"
                default:
                    code = "translate"
                }
                let message = "系统翻译失败：\(error)"
                DispatchQueue.main.async {
                    result(FlutterError(code: code, message: message, details: nil))
                }
            }
        }
    }

    /// `Task` 里的回调不在主线程，而 Flutter channel 的 result 必须在主线程回。
    private func reply(_ payload: [String: Any], _ result: @escaping FlutterResult) {
        DispatchQueue.main.async { result(payload) }
    }
}
