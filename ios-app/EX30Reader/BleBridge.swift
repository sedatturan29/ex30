import UIKit
import CoreBluetooth

/// window.AndroidBle'nin iPhone karşılığı (CoreBluetooth). Yalnızca Bluetooth LE adaptörler (IOS-Vlink);
/// klasik Bluetooth (Android-Vlink) iPhone'da uygulamalara açık değil.
final class BleBridge: NSObject, CBCentralManagerDelegate, CBPeripheralDelegate {
    private let js: (String) -> Void
    private weak var host: UIViewController?
    private var cm: CBCentralManager!
    private var found: [UUID: CBPeripheral] = [:]
    private var names: [UUID: String] = [:]
    private var scanning = false
    private var pickId: String?
    private var connectId: [UUID: String] = [:]          // bağlanma isteği → JS çağrı kimliği
    private var pendingSvc: [UUID: Int] = [:]             // servis keşfi bitmeyen sayısı
    private var notifyId: [String: String] = [:]          // "cihaz|servis|karakteristik" → çağrı kimliği
    private var writeId: [String: [String]] = [:]

    init(js: @escaping (String) -> Void, host: UIViewController) {
        self.js = js; self.host = host
        super.init()
        cm = CBCentralManager(delegate: self, queue: nil)
    }

    // MARK: Sayfadan gelen çağrılar
    func handle(fn: String, args: [Any], id: String) {
        switch fn {
        case "requestDevice": requestDevice(id)
        case "connect": connect(args.first as? String ?? "", id)
        case "startNotifications": startNotify(args.map { "\($0)" }, id)
        case "write": write(args, id)
        case "disconnect": if let p = periph(args.first as? String ?? "") { cm.cancelPeripheralConnection(p) }
        case "restoreDevice": if args.count >= 2 { saveLast(id: "\(args[0])", name: "\(args[1])") }
        case "copy": UIPasteboard.general.string = args.first as? String
        case "keepAlive": UIApplication.shared.isIdleTimerDisabled = (args.first as? Bool) ?? false
        case "saveFile": if args.count >= 3 { share(name: "\(args[0])", text: "\(args[2])") }
        default: break
        }
    }

    private func resolve(_ id: String, _ json: String) { js("window.__ble&&__ble._resolve(\(jsString(id)),\(json))") }
    private func reject(_ id: String, _ name: String, _ msg: String) { js("window.__ble&&__ble._reject(\(jsString(id)),\(jsString(name)),\(jsString(msg)))") }

    private static func full(_ u: CBUUID) -> String {
        let s = u.uuidString.lowercased()
        if s.count == 4 { return "0000\(s)-0000-1000-8000-00805f9b34fb" }
        if s.count == 8 { return "\(s)-0000-1000-8000-00805f9b34fb" }
        return s
    }
    private func periph(_ id: String) -> CBPeripheral? {
        guard let u = UUID(uuidString: id) else { return nil }
        if let p = found[u] { return p }
        if let p = cm.retrievePeripherals(withIdentifiers: [u]).first { found[u] = p; return p }
        return nil
    }
    private func saveLast(id: String, name: String) {
        let o = (try? JSONSerialization.data(withJSONObject: ["id": id, "name": name])).flatMap { String(data: $0, encoding: .utf8) } ?? ""
        UserDefaults.standard.set(o, forKey: "lastDevice")
        js("window.__iosLast=\(jsString(o));")
    }

    // MARK: Cihaz seçme: 4 sn tara, adı olanları listele (Vlink en üstte)
    private func requestDevice(_ id: String) {
        guard cm.state == .poweredOn else { reject(id, "NotFoundError", "Bluetooth kapalı ya da izin verilmedi (Ayarlar > EX30 Reader > Bluetooth)"); return }
        pickId = id; found.removeAll(); names.removeAll(); scanning = true
        cm.scanForPeripherals(withServices: nil, options: [CBCentralManagerScanOptionAllowDuplicatesKey: false])
        DispatchQueue.main.asyncAfter(deadline: .now() + 4) { [weak self] in self?.showPicker() }
    }
    private func showPicker() {
        cm.stopScan(); scanning = false
        guard let id = pickId else { return }
        let list = names.sorted { a, b in
            let va = a.value.lowercased().contains("vlink"), vb = b.value.lowercased().contains("vlink")
            return va != vb ? va : a.value < b.value
        }
        if list.isEmpty { pickId = nil; reject(id, "NotFoundError", "Cihaz bulunamadı: araç açık ve adaptör takılı mı?"); return }
        let sheet = UIAlertController(title: "OBD adaptörünü seçin", message: "Genelde IOS-Vlink", preferredStyle: .actionSheet)
        for (u, n) in list.prefix(12) {
            sheet.addAction(UIAlertAction(title: n, style: .default) { [weak self] _ in
                guard let self = self else { return }
                self.pickId = nil; self.saveLast(id: u.uuidString, name: n)
                let o = (try? JSONSerialization.data(withJSONObject: ["id": u.uuidString, "name": n])).flatMap { String(data: $0, encoding: .utf8) } ?? "{}"
                self.resolve(id, o)
            })
        }
        sheet.addAction(UIAlertAction(title: "Vazgeç", style: .cancel) { [weak self] _ in self?.pickId = nil; self?.reject(id, "NotFoundError", "Seçim iptal edildi") })
        if let pop = sheet.popoverPresentationController, let v = host?.view { pop.sourceView = v; pop.sourceRect = CGRect(x: v.bounds.midX, y: v.bounds.midY, width: 1, height: 1) }
        host?.present(sheet, animated: true)
    }

    // MARK: Bağlan + tüm servis ve karakteristikleri keşfet
    private func connect(_ devId: String, _ id: String) {
        guard cm.state == .poweredOn else { reject(id, "NetworkError", "Bluetooth kapalı"); return }
        guard let p = periph(devId) else { reject(id, "NotFoundError", "Adaptör bulunamadı, yeniden seçin"); return }
        p.delegate = self
        connectId[p.identifier] = id
        js("window.__iosRx=0;")
        cm.connect(p, options: nil)
    }
    func centralManager(_ c: CBCentralManager, didConnect p: CBPeripheral) { p.discoverServices(nil) }
    func centralManager(_ c: CBCentralManager, didFailToConnect p: CBPeripheral, error: Error?) {
        if let id = connectId.removeValue(forKey: p.identifier) { reject(id, "NetworkError", error?.localizedDescription ?? "Bağlanılamadı") }
    }
    func centralManager(_ c: CBCentralManager, didDisconnectPeripheral p: CBPeripheral, error: Error?) {
        if let id = connectId.removeValue(forKey: p.identifier) { reject(id, "NetworkError", "Bağlantı koptu") }
        js("window.__ble&&__ble._disconnected(\(jsString(p.identifier.uuidString)))")
    }
    func peripheral(_ p: CBPeripheral, didDiscoverServices error: Error?) {
        let svcs = p.services ?? []
        pendingSvc[p.identifier] = svcs.count
        if svcs.isEmpty { finishDiscovery(p) }
        for s in svcs { p.discoverCharacteristics(nil, for: s) }
    }
    func peripheral(_ p: CBPeripheral, didDiscoverCharacteristicsFor s: CBService, error: Error?) {
        let n = (pendingSvc[p.identifier] ?? 1) - 1
        pendingSvc[p.identifier] = n
        if n <= 0 { finishDiscovery(p) }
    }
    private func finishDiscovery(_ p: CBPeripheral) {
        guard let id = connectId.removeValue(forKey: p.identifier) else { return }
        var out: [[String: Any]] = []
        for s in p.services ?? [] {
            var chars: [[String: Any]] = []
            for c in s.characteristics ?? [] {
                let pr = c.properties
                chars.append(["uuid": BleBridge.full(c.uuid), "props": [
                    "read": pr.contains(.read), "write": pr.contains(.write), "writeWithoutResponse": pr.contains(.writeWithoutResponse),
                    "notify": pr.contains(.notify), "indicate": pr.contains(.indicate)]])
            }
            out.append(["uuid": BleBridge.full(s.uuid), "chars": chars])
        }
        let j = (try? JSONSerialization.data(withJSONObject: out)).flatMap { String(data: $0, encoding: .utf8) } ?? "[]"
        resolve(id, j)
    }

    private func findChar(_ p: CBPeripheral, _ svc: String, _ chr: String) -> CBCharacteristic? {
        for s in p.services ?? [] where BleBridge.full(s.uuid) == svc.lowercased() {
            for c in s.characteristics ?? [] where BleBridge.full(c.uuid) == chr.lowercased() { return c }
        }
        return nil
    }

    // MARK: Bildirim (adaptörün cevapları)
    private func startNotify(_ a: [String], _ id: String) {
        guard a.count >= 3, let p = periph(a[0]), let c = findChar(p, a[1], a[2]) else { reject(id, "NotFoundError", "Karakteristik yok"); return }
        notifyId[a[0] + "|" + a[1].lowercased() + "|" + a[2].lowercased()] = id
        p.setNotifyValue(true, for: c)
    }
    func peripheral(_ p: CBPeripheral, didUpdateNotificationStateFor c: CBCharacteristic, error: Error?) {
        guard let s = c.service else { return }
        let k = p.identifier.uuidString + "|" + BleBridge.full(s.uuid) + "|" + BleBridge.full(c.uuid)
        if let id = notifyId.removeValue(forKey: k) {
            if let e = error { reject(id, "NetworkError", e.localizedDescription) } else { resolve(id, "true") }
        }
    }
    func peripheral(_ p: CBPeripheral, didUpdateValueFor c: CBCharacteristic, error: Error?) {
        guard let v = c.value, let s = c.service else { return }
        js("window.__iosRx=(window.__iosRx||0)+\(v.count);window.__ble&&__ble._notify(\(jsString(p.identifier.uuidString)),\(jsString(BleBridge.full(s.uuid))),\(jsString(BleBridge.full(c.uuid))),\(jsString(v.base64EncodedString())))")
    }

    // MARK: Yazma (AT ve UDS okuma komutları; sayfa ne gönderirse)
    private func write(_ a: [Any], _ id: String) {
        guard a.count >= 5, let dev = a[0] as? String, let svc = a[1] as? String, let chr = a[2] as? String, let b64 = a[3] as? String,
              let p = periph(dev), let c = findChar(p, svc, chr), let data = Data(base64Encoded: b64) else { reject(id, "NotFoundError", "Yazılamadı"); return }
        let withResp = (a[4] as? Bool) ?? false
        if withResp && c.properties.contains(.write) {
            let k = dev + "|" + BleBridge.full(c.uuid)
            writeId[k, default: []].append(id)
            p.writeValue(data, for: c, type: .withResponse)
        } else {
            p.writeValue(data, for: c, type: .withoutResponse)
            resolve(id, "true")
        }
    }
    func peripheral(_ p: CBPeripheral, didWriteValueFor c: CBCharacteristic, error: Error?) {
        let k = p.identifier.uuidString + "|" + BleBridge.full(c.uuid)
        guard var q = writeId[k], !q.isEmpty else { return }
        let id = q.removeFirst(); writeId[k] = q
        if let e = error { reject(id, "NetworkError", e.localizedDescription) } else { resolve(id, "true") }
    }

    // MARK: Tarama sonuçları ve durum
    func centralManager(_ c: CBCentralManager, didDiscover p: CBPeripheral, advertisementData ad: [String: Any], rssi: NSNumber) {
        let n = (ad[CBAdvertisementDataLocalNameKey] as? String) ?? p.name
        guard let name = n, !name.isEmpty else { return }
        found[p.identifier] = p; names[p.identifier] = name
    }
    func centralManagerDidUpdateState(_ c: CBCentralManager) {
        js("window.__iosAvail=\(c.state == .poweredOn ? "true" : "false");")
    }

    // MARK: Dosya kaydetme → paylaşım menüsü (Dosyalar'a kaydet, Telegram, AirDrop…)
    private func share(name: String, text: String) {
        let safe = name.replacingOccurrences(of: "/", with: "_")
        let url = FileManager.default.temporaryDirectory.appendingPathComponent(safe)
        do { try text.write(to: url, atomically: true, encoding: .utf8) } catch { return }
        let vc = UIActivityViewController(activityItems: [url], applicationActivities: nil)
        if let pop = vc.popoverPresentationController, let v = host?.view { pop.sourceView = v; pop.sourceRect = CGRect(x: v.bounds.midX, y: v.bounds.midY, width: 1, height: 1) }
        host?.present(vc, animated: true)
    }
}
