#if canImport(Cordova)
import Cordova
#endif
import Foundation
import MobileCoreServices
import UIKit
import UniformTypeIdentifiers

private struct ShareFailure: Error {
    let code: String
    let message: String
    let index: Int?

    init(_ code: String, _ message: String, index: Int? = nil) {
        self.code = code
        self.message = message
        self.index = index
    }

    var payload: [String: Any] {
        var result: [String: Any] = ["code": code, "message": message]
        if let index = index { result["index"] = index }
        return result
    }
}

private enum ShareFiles {
    // One queue per process also serializes cleanup across Cordova windows.
    static let queue = DispatchQueue(label: "vn.davatar.share.files", qos: .userInitiated)
    static let manager = FileManager.default
    static let temporary = manager.temporaryDirectory.standardizedFileURL.resolvingSymlinksInPath()
    static let staging = temporary.appendingPathComponent("davatar-share", isDirectory: true)

    static var inputRoots: [URL] {
        let home = URL(fileURLWithPath: NSHomeDirectory(), isDirectory: true)
            .standardizedFileURL.resolvingSymlinksInPath()
        return ["Documents", "Library/Caches", "Library/Application Support", "Library/NoCloud",
                "Library/Cloud", "tmp"].map { home.appendingPathComponent($0, isDirectory: true) }
    }

    static func preferredExtension(forMIMEType mime: String) -> String? {
        if #available(iOS 14.0, *) {
            return UTType(mimeType: mime)?.preferredFilenameExtension
        }
        guard let identifier = UTTypeCreatePreferredIdentifierForTag(
            kUTTagClassMIMEType, mime as CFString, nil
        )?.takeRetainedValue() else { return nil }
        guard let extensionTag = UTTypeCopyPreferredTagWithClass(
            identifier, kUTTagClassFilenameExtension
        )?.takeRetainedValue() else { return nil }
        return extensionTag as String
    }

    static func items(for options: [String: Any]) throws -> [Any] {
        var items: [Any] = []
        if let text = options["text"] as? String, !text.isEmpty {
            items.append(text)
        }
        if let raw = options["url"] {
            guard let string = raw as? String, let url = URL(string: string),
                  ["https", "http"].contains(url.scheme?.lowercased() ?? ""),
                  let host = url.host, !host.isEmpty else {
                throw ShareFailure("INVALID_ARGUMENT", "Provide an HTTP or HTTPS URL.")
            }
            items.append(url)
        }

        let files = options["files"] ?? []
        guard let list = files as? [Any] else {
            throw ShareFailure("INVALID_ARGUMENT", "files must be an array.")
        }
        if !list.isEmpty {
            items.append(contentsOf: try stage(list))
        }
        guard !items.isEmpty else {
            throw ShareFailure("INVALID_ARGUMENT", "Provide text, a URL, or at least one file.")
        }
        return items
    }

    // UIKit and share extensions may read a URL after the sheet closes. Keep a private
    // snapshot until a later cleanup; iOS may also reclaim its temporary directory.
    static func prune() {
        guard staging.resolvingSymlinksInPath().path == staging.path,
              let entries = try? manager.contentsOfDirectory(at: staging, includingPropertiesForKeys: nil)
        else { return }
        let cutoff = Date().timeIntervalSince1970 - 24 * 60 * 60
        for entry in entries {
            let parts = entry.lastPathComponent.split(separator: "_", maxSplits: 1)
            if parts.count == 2, let created = TimeInterval(parts[0]), created < cutoff,
               UUID(uuidString: String(parts[1])) != nil {
                try? manager.removeItem(at: entry)
            }
        }
    }

    static func stage(_ files: [Any]) throws -> [URL] {
        prune()
        let name = "\(Int(Date().timeIntervalSince1970))_\(UUID().uuidString)"
        let batch = staging.appendingPathComponent(name, isDirectory: true)
        var result: [URL] = []
        do {
            guard staging.resolvingSymlinksInPath().path == staging.path else {
                throw ShareFailure("FILE_UNREADABLE", "The temporary share directory is unavailable.", index: 0)
            }
            try manager.createDirectory(at: batch, withIntermediateDirectories: true)
            let roots = inputRoots
            for (index, value) in files.enumerated() {
                guard let file = value as? [String: Any], let uri = file["uri"] as? String,
                      let input = URL(string: uri), input.isFileURL, input.path.hasPrefix("/"),
                      input.host == nil || input.host == "" || input.host == "localhost" else {
                    throw ShareFailure("FILE_UNREADABLE", "Provide a local file URL.", index: index)
                }
                let source = input.standardizedFileURL.resolvingSymlinksInPath()
                guard roots.contains(where: { source.path.hasPrefix($0.path + "/") }),
                      try source.resourceValues(forKeys: [.isRegularFileKey]).isRegularFile == true else {
                    throw ShareFailure("FILE_UNREADABLE", "The file is outside a shareable folder or cannot be read.", index: index)
                }
                var filename = file["name"] as? String ?? source.lastPathComponent
                guard !filename.isEmpty, filename != ".", filename != "..",
                      !filename.contains("/"), !filename.contains("\\"),
                      filename.rangeOfCharacter(from: .controlCharacters) == nil else {
                    throw ShareFailure("INVALID_ARGUMENT", "Provide a filename without path components.", index: index)
                }
                // UIKit derives a file URL's type from its extension. Preserve explicit
                // extensions and recover one for display names such as "Receipt".
                if (filename as NSString).pathExtension.isEmpty {
                    let mimeExtension = (file["mimeType"] as? String).flatMap(preferredExtension(forMIMEType:))
                    let ext = mimeExtension ?? source.pathExtension
                    if !ext.isEmpty { filename += "." + ext }
                }
                let directory = batch.appendingPathComponent(String(index), isDirectory: true)
                try manager.createDirectory(at: directory, withIntermediateDirectories: false)
                let destination = directory.appendingPathComponent(filename, isDirectory: false)
                try manager.copyItem(at: source, to: destination)
                result.append(destination)
            }
            return result
        } catch {
            if staging.resolvingSymlinksInPath().path == staging.path { try? manager.removeItem(at: batch) }
            if let failure = error as? ShareFailure { throw failure }
            throw ShareFailure("FILE_UNREADABLE", "The file could not be prepared for sharing.", index: result.count)
        }
    }
}

@objc(DavatarShare)
final class DavatarShare: CDVPlugin {
    private var request: UUID?
    private var pendingCallback: String?
    private weak var sheet: UIActivityViewController?

    override func pluginInitialize() {
        super.pluginInitialize()
        ShareFiles.queue.async { ShareFiles.prune() }
    }

    @objc(share:)
    func share(_ command: CDVInvokedUrlCommand) {
        DispatchQueue.main.async {
            guard self.request == nil else {
                self.reject(command.callbackId, ShareFailure("BUSY", "A share is already in progress."))
                return
            }
            guard let options = command.arguments.first as? [String: Any] else {
                self.reject(command.callbackId, ShareFailure("INVALID_ARGUMENT", "Provide share options."))
                return
            }
            guard self.presenter() != nil else {
                self.reject(command.callbackId, ShareFailure("UNAVAILABLE", "Sharing requires an active app window."))
                return
            }
            let id = UUID()
            self.request = id
            self.pendingCallback = command.callbackId
            ShareFiles.queue.async {
                let result = Result { try ShareFiles.items(for: options) }
                DispatchQueue.main.async {
                    guard self.request == id else { return }
                    switch result {
                    case .success(let items):
                        self.present(items, anchor: options["anchor"] as? [String: NSNumber], request: id)
                    case .failure(let error):
                        self.fail(error as? ShareFailure ?? ShareFailure("UNAVAILABLE", "Could not prepare sharing."))
                    }
                }
            }
        }
    }

    @MainActor private func presenter() -> UIViewController? {
        guard let controller = viewController, let window = controller.viewIfLoaded?.window,
              controller.presentedViewController == nil, !controller.isBeingDismissed,
              controller.transitionCoordinator == nil else { return nil }
        if let scene = window.windowScene {
            return scene.activationState == .foregroundActive ? controller : nil
        }
        return UIApplication.shared.applicationState == .active ? controller : nil
    }

    @MainActor private func present(_ items: [Any], anchor: [String: NSNumber]?, request id: UUID) {
        guard let controller = presenter() else {
            fail(ShareFailure("UNAVAILABLE", "The app window cannot present the share sheet."))
            return
        }
        let activity = UIActivityViewController(activityItems: items, applicationActivities: nil)
        if let popover = activity.popoverPresentationController {
            let source: UIView = webView ?? controller.view
            popover.sourceView = source
            popover.sourceRect = anchorRect(anchor, in: source.bounds)
        }
        sheet = activity
        activity.completionWithItemsHandler = { [weak self] _, _, _, _ in
            DispatchQueue.main.async {
                guard let self = self, self.request == id else { return }
                self.opened()
                self.clear()
            }
        }
        controller.present(activity, animated: true) { [weak self] in
            if self?.request == id { self?.opened() }
        }
        activity.presentationController?.delegate = self
        if activity.presentingViewController == nil {
            fail(ShareFailure("UNAVAILABLE", "The share sheet could not be opened."))
        }
    }

    private func anchorRect(_ anchor: [String: NSNumber]?, in bounds: CGRect) -> CGRect {
        let fallback = CGRect(x: bounds.midX, y: bounds.midY, width: 1, height: 1)
        guard let anchor = anchor, let x = anchor["x"], let y = anchor["y"],
              let width = anchor["width"], let height = anchor["height"],
              let vw = anchor["viewportWidth"], let vh = anchor["viewportHeight"],
              [x, y, width, height, vw, vh].allSatisfy({ $0.doubleValue.isFinite }),
              width.doubleValue > 0, height.doubleValue > 0, vw.doubleValue > 0, vh.doubleValue > 0
        else { return fallback }
        let scaleX = bounds.width / CGFloat(vw.doubleValue)
        let scaleY = bounds.height / CGFloat(vh.doubleValue)
        let rect = CGRect(x: bounds.minX + CGFloat(x.doubleValue) * scaleX,
                          y: bounds.minY + CGFloat(y.doubleValue) * scaleY,
                          width: CGFloat(width.doubleValue) * scaleX,
                          height: CGFloat(height.doubleValue) * scaleY).intersection(bounds)
        return rect.isEmpty || rect.isNull ? fallback : rect
    }

    private func opened() {
        guard let callback = pendingCallback else { return }
        pendingCallback = nil
        let result = CDVPluginResult(status: .ok, messageAs: ["status": "opened"])
        commandDelegate.send(result, callbackId: callback)
    }

    private func reject(_ callback: String, _ error: ShareFailure) {
        let result = CDVPluginResult(status: .error, messageAs: error.payload)
        commandDelegate.send(result, callbackId: callback)
    }

    private func fail(_ error: ShareFailure) {
        if let callback = pendingCallback { reject(callback, error) }
        clear()
    }

    private func clear() {
        request = nil
        pendingCallback = nil
        sheet = nil
    }

    override func onReset() {
        super.onReset()
        DispatchQueue.main.async {
            let presented = self.sheet
            self.clear()
            presented?.dismiss(animated: false)
        }
    }
}

extension DavatarShare: UIAdaptivePresentationControllerDelegate {
    func presentationControllerDidDismiss(_ presentationController: UIPresentationController) {
        if presentationController.presentedViewController === sheet {
            opened()
            clear()
        }
    }
}
