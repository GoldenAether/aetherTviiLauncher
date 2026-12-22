import SwiftUI
import WebKit

@main
struct TVRemoteApp: App {
    var body: some Scene { WindowGroup { Root() } }
}

struct Root: View {
    @AppStorage("host") private var host = ""
    @State private var typed = ""

    var body: some View {
        if host.isEmpty {
            VStack(spacing: 20) {
                Text("Your TV's address").font(.title.bold())
                TextField("192.168.1.205", text: $typed)
                    .keyboardType(.decimalPad).textFieldStyle(.roundedBorder)
                Button("Connect") { host = typed.trimmingCharacters(in: .whitespaces) }
                    .buttonStyle(.borderedProminent)
            }
            .padding(32)
            .onAppear { typed = UserDefaults.standard.string(forKey: "last") ?? "" }
        } else {
            Remote(host: host) {
                UserDefaults.standard.set(host, forKey: "last")
                host = ""
            }
            .ignoresSafeArea()
        }
    }
}

/** Shows the remote page that the TV serves. */
struct Remote: UIViewRepresentable {
    let host: String
    let failed: () -> Void

    func makeCoordinator() -> Coordinator { Coordinator(failed) }

    func makeUIView(context: Context) -> WKWebView {
        let web = WKWebView()
        web.navigationDelegate = context.coordinator
        web.isOpaque = false
        web.backgroundColor = .black
        if let url = URL(string: "http://\(host):8765/") {
            web.load(URLRequest(url: url, timeoutInterval: 8))
        }
        return web
    }

    func updateUIView(_ view: WKWebView, context: Context) {}

    class Coordinator: NSObject, WKNavigationDelegate {
        let failed: () -> Void
        init(_ failed: @escaping () -> Void) { self.failed = failed }
        func webView(_ w: WKWebView, didFailProvisionalNavigation n: WKNavigation!, withError e: Error) { failed() }
    }
}
