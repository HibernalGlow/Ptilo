import Cocoa
import FlutterMacOS

class MainFlutterWindow: NSWindow {
  private var gpuPresentBridge: GpuPresentBridgeMac?
  /// 必须持有：TranslationBridgeMac 的 channel handler 通过弱引用回调自身。
  private var translationBridge: TranslationBridgeMac?

  override func awakeFromNib() {
    let flutterViewController = FlutterViewController()
    let windowFrame = self.frame
    self.contentViewController = flutterViewController
    self.setFrame(windowFrame, display: true)

    RegisterGeneratedPlugins(registry: flutterViewController)

    gpuPresentBridge = GpuPresentBridgeMac(
      textureRegistry: flutterViewController.engine,
      binaryMessenger: flutterViewController.engine.binaryMessenger
    )
    translationBridge = TranslationBridgeMac()
    translationBridge?.install(on: flutterViewController.engine.binaryMessenger)

    super.awakeFromNib()

    installFullscreenTitlebarObservers()
  }

  // MARK: - 原生全屏期间收走标题栏那条

  private var nativeTitlebarContainer: NSView? {
    standardWindowButton(.closeButton)?.superview?.superview
  }

  private func installFullscreenTitlebarObservers() {
    let center = NotificationCenter.default
    for (selector, name) in [
      (#selector(handleWillEnterFullScreen(_:)), NSWindow.willEnterFullScreenNotification),
      (#selector(handleDidEnterFullScreen(_:)), NSWindow.didEnterFullScreenNotification),
      (#selector(handleDidExitFullScreen(_:)), NSWindow.didExitFullScreenNotification),
    ] {
      center.addObserver(self, selector: selector, name: name, object: self)
    }
  }

  @objc private func handleWillEnterFullScreen(_ notification: Notification) {
    nativeTitlebarContainer?.isHidden = true
  }

  @objc private func handleDidEnterFullScreen(_ notification: Notification) {
    nativeTitlebarContainer?.isHidden = true
  }

  @objc private func handleDidExitFullScreen(_ notification: Notification) {
    nativeTitlebarContainer?.isHidden = false
  }
}
