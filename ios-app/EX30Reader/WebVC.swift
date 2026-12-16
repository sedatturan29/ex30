import UIKit
import WebKit

/// EX30 Reader iPhone uygulaması: Android uygulamasıyla aynı sayfayı (ex30-reader.html) gösterir.
/// Sayfa Bluetooth'u `window.AndroidBle` köprüsü üzerinden kullanır; burada o köprü CoreBluetooth ile sağlanır
/// (ios-shim.js + BleBridge.swift). OBD erişimi yalnızca okumadır; sayfa ne gönderirse o yazılır (AT ve UDS 0x22).
final class WebVC: UIViewController, WKScriptMessageHandler, WKUIDelegate, WKNavigationDelegate {
    private var web: WKWebView!
    private var ble: BleBridge!

    override var preferredStatusBarStyle: UIStatusBarStyle { .lightContent }

    override func viewDidLoad() {
        super.viewDidLoad()
        view.backgroundColor = UIColor(red: 0.055, green: 0.067, blue: 0.086, alpha: 1)
        let cfg = WKWebViewConfiguration()
        let uc = WKUserContentController()
        // Köprü betikleri sayfadan önce: önce iOS uyarlaması (AndroidBle), sonra Android'deki navigator.bluetooth uyarlaması
        if let version = Bundle.main.object(forInfoDictionaryKey: "CFBundleShortVersionString") as? String {
            uc.addUserScript(WKUserScript(source: "window.__readerVersion=" + jsString(version) + ";", injectionTime: .atDocumentStart, forMainFrameOnly: true))
        }
        let last = UserDefaults.standard.string(forKey: "lastDevice") ?? ""
        uc.addUserScript(WKUserScript(source: "window.__iosLast=" + jsString(last) + ";", injectionTime: .atDocumentStart, forMainFrameOnly: true))
        for f in ["ios-shim", "ble-polyfill"] {
            if let u = Bundle.main.url(forResource: f, withExtension: "js", subdirectory: "www"), let s = try? String(contentsOf: u) {
                uc.addUserScript(WKUserScript(source: s, injectionTime: .atDocumentStart, forMainFrameOnly: true))
            }
        }
        uc.add(self, name: "ble")
        cfg.userContentController = uc
        cfg.allowsInlineMediaPlayback = true
        cfg.preferences.setValue(true, forKey: "allowFileAccessFromFileURLs")
        web = WKWebView(frame: view.bounds, configuration: cfg)
        web.autoresizingMask = [.flexibleWidth, .flexibleHeight]
        web.isOpaque = false
        web.backgroundColor = view.backgroundColor
        web.scrollView.backgroundColor = view.backgroundColor
        web.uiDelegate = self
        web.navigationDelegate = self
        if #available(iOS 16.4, *) { web.isInspectable = true }
        view.addSubview(web)
        ble = BleBridge(js: { [weak self] s in DispatchQueue.main.async { self?.web.evaluateJavaScript(s, completionHandler: nil) } }, host: self)
        if let page = Bundle.main.url(forResource: "ex30-reader", withExtension: "html", subdirectory: "www") {
            web.loadFileURL(page, allowingReadAccessTo: page.deletingLastPathComponent())
        }
    }

    // Sayfadan gelen çağrılar: {fn, args:[...], id}
    func userContentController(_ c: WKUserContentController, didReceive m: WKScriptMessage) {
        guard let o = m.body as? [String: Any], let fn = o["fn"] as? String else { return }
        let a = o["args"] as? [Any] ?? []
        let id = o["id"] as? String ?? ""
        ble.handle(fn: fn, args: a, id: id)
    }

    // window.alert / confirm / prompt
    func webView(_ w: WKWebView, runJavaScriptAlertPanelWithMessage msg: String, initiatedByFrame f: WKFrameInfo, completionHandler: @escaping () -> Void) {
        let a = UIAlertController(title: nil, message: msg, preferredStyle: .alert)
        a.addAction(UIAlertAction(title: "Tamam", style: .default) { _ in completionHandler() })
        present(a, animated: true)
    }
    func webView(_ w: WKWebView, runJavaScriptConfirmPanelWithMessage msg: String, initiatedByFrame f: WKFrameInfo, completionHandler: @escaping (Bool) -> Void) {
        let a = UIAlertController(title: nil, message: msg, preferredStyle: .alert)
        a.addAction(UIAlertAction(title: "Vazgeç", style: .cancel) { _ in completionHandler(false) })
        a.addAction(UIAlertAction(title: "Evet", style: .default) { _ in completionHandler(true) })
        present(a, animated: true)
    }
    func webView(_ w: WKWebView, runJavaScriptTextInputPanelWithPrompt p: String, defaultText d: String?, initiatedByFrame f: WKFrameInfo, completionHandler: @escaping (String?) -> Void) {
        let a = UIAlertController(title: nil, message: p, preferredStyle: .alert)
        a.addTextField { $0.text = d }
        a.addAction(UIAlertAction(title: "Vazgeç", style: .cancel) { _ in completionHandler(nil) })
        a.addAction(UIAlertAction(title: "Tamam", style: .default) { _ in completionHandler(a.textFields?.first?.text) })
        present(a, animated: true)
    }
    // Dış bağlantılar (Telegram, GitHub) Safari'de açılsın
    func webView(_ w: WKWebView, decidePolicyFor n: WKNavigationAction, decisionHandler: @escaping (WKNavigationActionPolicy) -> Void) {
        if let u = n.request.url, let s = u.scheme, s == "http" || s == "https", n.targetFrame == nil || n.navigationType == .linkActivated {
            UIApplication.shared.open(u); decisionHandler(.cancel); return
        }
        decisionHandler(.allow)
    }
    func webView(_ w: WKWebView, createWebViewWith c: WKWebViewConfiguration, for n: WKNavigationAction, windowFeatures: WKWindowFeatures) -> WKWebView? {
        if let u = n.request.url { UIApplication.shared.open(u) }
        return nil
    }
}

func jsString(_ s: String) -> String {
    let d = try? JSONSerialization.data(withJSONObject: [s])
    let a = d.flatMap { String(data: $0, encoding: .utf8) } ?? "[\"\"]"
    return String(a.dropFirst().dropLast())
}
