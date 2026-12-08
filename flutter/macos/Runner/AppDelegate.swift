import Cocoa
import FlutterMacOS
import Darwin

@main
class AppDelegate: FlutterAppDelegate {
  private var activity: NSObjectProtocol?
  private var launchLockFD: Int32 = -1
  private var openIntentChannel: FlutterMethodChannel?
  private var pendingOpenPaths: [String] = []
  private var dartAcceptsOpenPaths = false

  override func applicationShouldTerminateAfterLastWindowClosed(_ sender: NSApplication) -> Bool {
    return false
  }

  override func applicationShouldHandleReopen(_ sender: NSApplication, hasVisibleWindows flag: Bool) -> Bool {
    if !flag {
      for window in NSApp.windows {
        if window.isMiniaturized {
          window.deminiaturize(self)
        } else if !window.isVisible {
          window.setIsVisible(true)
        }
        window.makeKeyAndOrderFront(self)
      }
      NSApp.activate(ignoringOtherApps: true)
    }
    return true
  }

  override func applicationSupportsSecureRestorableState(_ app: NSApplication) -> Bool {
    return true
  }

  // MARK: - 访达「打开方式 → Venire」

  private static let openIntentChannelName = "com.breeze.macos/openIntent"

  override func application(_ application: NSApplication, open urls: [URL]) {
    enqueueOpenPaths(urls.map { $0.path })
    super.application(application, open: urls)
  }

  private func enqueueOpenPaths(_ paths: [String]) {
    let usable = paths.filter { !$0.isEmpty }
    guard !usable.isEmpty else { return }
    pendingOpenPaths.append(contentsOf: usable)
    attachOpenIntentChannelIfNeeded()
    flushOpenPaths()
  }

  private func flushOpenPaths() {
    guard dartAcceptsOpenPaths, let channel = openIntentChannel else { return }
    guard !pendingOpenPaths.isEmpty else { return }
    let paths = pendingOpenPaths
    pendingOpenPaths = []
    channel.invokeMethod("openPaths", arguments: paths)
  }

  private func attachOpenIntentChannelIfNeeded() {
    guard openIntentChannel == nil else { return }
    let candidate = NSApp.mainWindow?.contentViewController
      ?? NSApp.windows.first(where: { $0.contentViewController is FlutterViewController })?.contentViewController
    guard let controller = candidate as? FlutterViewController else { return }

    let channel = FlutterMethodChannel(
      name: AppDelegate.openIntentChannelName,
      binaryMessenger: controller.engine.binaryMessenger
    )
    channel.setMethodCallHandler { [weak self] call, result in
      guard let self = self else {
        result(nil)
        return
      }
      switch call.method {
      case "takePending":
        let paths = self.pendingOpenPaths
        self.pendingOpenPaths = []
        self.dartAcceptsOpenPaths = true
        result(paths)
      default:
        result(FlutterMethodNotImplemented)
      }
    }
    openIntentChannel = channel
  }

  override func applicationDidFinishLaunching(_ notification: Notification) {
    if launchLockFD == -1 {
      let identity = Bundle.main.bundleIdentifier ?? "com.hibernalglow.ptilo"
      let lockPath = (NSHomeDirectory() as NSString)
        .appendingPathComponent("Library/Application Support/\(identity)/.launch.lock")
      let fileManager = FileManager.default
      let lockDir = (lockPath as NSString).deletingLastPathComponent

      if !fileManager.fileExists(atPath: lockDir) {
        try? fileManager.createDirectory(
          atPath: lockDir,
          withIntermediateDirectories: true,
          attributes: nil
        )
      }

      launchLockFD = open(lockPath, O_CREAT | O_RDWR, S_IRUSR | S_IWUSR)
      if launchLockFD == -1 || flock(launchLockFD, LOCK_EX | LOCK_NB) != 0 {
        let runningApps = NSRunningApplication.runningApplications(withBundleIdentifier: Bundle.main.bundleIdentifier ?? "")
        for app in runningApps where app.processIdentifier != getpid() {
          app.activate(options: [.activateIgnoringOtherApps, .activateAllWindows])
          break
        }
        if launchLockFD != -1 {
          close(launchLockFD)
          launchLockFD = -1
        }
        NSApp.terminate(nil)
        return
      }
    }

    attachOpenIntentChannelIfNeeded()

    guard let controller = (NSApp.mainWindow?.contentViewController
        ?? NSApp.windows.first(where: { $0.contentViewController is FlutterViewController })?.contentViewController) as? FlutterViewController else {
      super.applicationDidFinishLaunching(notification)
      return
    }
    let channel = FlutterMethodChannel(name: "com.breeze.macos/activity", binaryMessenger: controller.engine.binaryMessenger)

    channel.setMethodCallHandler { [weak self] (call: FlutterMethodCall, result: @escaping FlutterResult) in
      switch call.method {
      case "startActivity":
        self?.startActivity(result: result)
      case "stopActivity":
        self?.stopActivity(result: result)
      default:
        result(FlutterMethodNotImplemented)
      }
    }

    let launchSelector = #selector(
      NSApplicationDelegate.applicationDidFinishLaunching(_:)
    )
    if FlutterAppDelegate.instancesRespond(to: launchSelector) {
      super.applicationDidFinishLaunching(notification)
    }
  }

  private func startActivity(result: @escaping FlutterResult) {
    if activity == nil {
      activity = ProcessInfo.processInfo.beginActivity(
        options: [
          .userInitiated,
          .idleSystemSleepDisabled,
          .suddenTerminationDisabled
        ],
        reason: "正在后台同步/下载内容"
      )
    }
    result(true)
  }

  private func stopActivity(result: @escaping FlutterResult) {
    if let activity = activity {
      ProcessInfo.processInfo.endActivity(activity)
      self.activity = nil
    }
    result(true)
  }
}
