import AppKit

// Le programme de « Rise of Isles.app ». Il démarre la fenêtre, écrite en Java, et reste derrière elle.
//
// macOS accorde le micro à l'application dont descend le jeu. Un script qui céderait sa place à
// Java ferait porter la demande à Java, qui vit hors de l'application : elle serait refusée.

let resources = Bundle.main.resourceURL!

/// Java 17 : celui que macOS connaît, sinon celui de Homebrew.
func findJava() -> URL? {
    let ask = Process()
    let answer = Pipe()
    ask.executableURL = URL(fileURLWithPath: "/usr/libexec/java_home")
    ask.arguments = ["-F", "-v", "17"]
    ask.standardOutput = answer
    ask.standardError = FileHandle.nullDevice
    var homes: [String] = []
    if (try? ask.run()) != nil {
        let data = answer.fileHandleForReading.readDataToEndOfFile()
        ask.waitUntilExit()
        if ask.terminationStatus == 0 {
            homes.append(String(decoding: data, as: UTF8.self).trimmingCharacters(in: .whitespacesAndNewlines))
        }
    }
    #if arch(arm64)
    homes.append("/opt/homebrew/opt/openjdk@17")
    #else
    homes.append("/usr/local/opt/openjdk@17")
    #endif
    return homes.map { URL(fileURLWithPath: $0 + "/bin/java") }
        .first { FileManager.default.isExecutableFile(atPath: $0.path) }
}

func fail(_ message: String, _ detail: String = "") -> Never {
    let alert = NSAlert()
    alert.messageText = message
    alert.informativeText = detail
    NSApp.activate(ignoringOtherApps: true)
    alert.runModal()
    exit(1)
}

final class Relay: NSObject, NSApplicationDelegate {
    let window = Process()

    func applicationDidFinishLaunching(_ notification: Notification) {
        guard let java = findJava() else { fail("Il faut Java 17 pour ouvrir Rise of Isles.") }
        let log = FileManager.default.homeDirectoryForCurrentUser
            .appendingPathComponent("Library/Logs/rise-of-isles-launcher.log")
        FileManager.default.createFile(atPath: log.path, contents: nil)
        if let output = try? FileHandle(forWritingTo: log) {
            window.standardOutput = output
            window.standardError = output
        }
        window.executableURL = java
        window.arguments = [
            "-Xdock:name=Rise of Isles", "-Xdock:icon=" + resources.appendingPathComponent("icone.icns").path,
            "-jar", resources.appendingPathComponent("launcher.jar").path,
        ]
        window.terminationHandler = { ended in
            if ended.terminationStatus == 0 { exit(0) }
            DispatchQueue.main.async { fail("Rise of Isles s'est arrêté.", "Le détail est dans \(log.path)") }
        }
        do { try window.run() } catch { fail("Rise of Isles ne s'ouvre pas : \(error.localizedDescription)") }
    }

    /// Rouvrir l'application pendant qu'elle tourne : c'est la fenêtre de Java que l'on veut voir.
    func applicationShouldHandleReopen(_ sender: NSApplication, hasVisibleWindows: Bool) -> Bool {
        guard let java = NSRunningApplication(processIdentifier: window.processIdentifier) else { return false }
        if #available(macOS 14.0, *) {
            NSApp.yieldActivation(to: java)
            java.activate(from: .current, options: [.activateAllWindows])
        } else {
            java.activate(options: [.activateAllWindows, .activateIgnoringOtherApps])
        }
        return false
    }
}

let relay = Relay()
NSApplication.shared.delegate = relay
NSApplication.shared.run()
