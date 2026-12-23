import SwiftUI
import Vision
import CryptoKit

enum Fingerprint {
    static func color(_ image: CGImage) -> String? {
        var rgba = [UInt8](repeating: 0, count: 4 * 16 * 16)
        let ok = rgba.withUnsafeMutableBytes { buffer -> Bool in
            guard let context = CGContext(data: buffer.baseAddress, width: 16, height: 16, bitsPerComponent: 8,
                    bytesPerRow: 64, space: CGColorSpaceCreateDeviceRGB(),
                    bitmapInfo: CGImageAlphaInfo.premultipliedLast.rawValue) else { return false }
            context.interpolationQuality = .high
            context.draw(image, in: CGRect(x: 0, y: 0, width: 16, height: 16))
            return true
        }
        guard ok else { return nil }
        var counts = [Int](repeating: 0, count: 4)
        for y in 4..<12 {
            for x in 4..<12 {
                let i = (16*y + x) * 4
                if let index = classify(Int(rgba[i]), Int(rgba[i+1]), Int(rgba[i+2])) { counts[index] += 1 }
            }
        }
        guard let index = counts.firstIndex(where: { $0 >= 34 }) else { return nil }
        return Mission.colors[index]
    }

    static func classify(_ r: Int, _ g: Int, _ b: Int) -> Int? {
        if max(r,g,b) < 55 || max(r,g,b) - min(r,g,b) < 36 { return nil }
        if min(r,g) - b > 35 && abs(r-g) < 60 { return 1 }
        if r - max(g,b) > 25 { return 0 }
        if g - max(r,b) > 18 { return 2 }
        if b - max(r,g) > 25 { return 3 }
        return nil
    }

    static func value(_ image: CGImage, barcode: Bool) -> String? {
        if barcode {
            let request = VNDetectBarcodesRequest()
            try? VNImageRequestHandler(cgImage: image).perform([request])
            guard let payload = request.results?.first?.payloadStringValue else { return nil }
            return Data(SHA256.hash(data: Data(payload.utf8))).base64EncodedString()
        }
        var pixels = [UInt8](repeating: 0, count: 576)
        let drawn = pixels.withUnsafeMutableBytes { buffer -> Bool in
            guard let context = CGContext(data: buffer.baseAddress, width: 24, height: 24, bitsPerComponent: 8,
                    bytesPerRow: 24, space: CGColorSpaceCreateDeviceGray(), bitmapInfo: 0) else { return false }
            context.interpolationQuality = .high
            context.draw(image, in: CGRect(x: 0, y: 0, width: 24, height: 24))
            return true
        }
        guard drawn else { return nil }
        let mean = pixels.map(Double.init).reduce(0,+) / 576
        let variance = pixels.map { pow(Double($0) - mean, 2) }.reduce(0,+) / 576
        guard variance > 144 else { return nil }
        return Data(pixels).base64EncodedString()
    }

    static func matches(_ a: String, _ b: String, barcode: Bool) -> Bool {
        if barcode { return !a.isEmpty && a == b }
        guard let x = Data(base64Encoded: a), let y = Data(base64Encoded: b), x.count == 576, y.count == 576 else { return false }
        let meanX = x.map(Double.init).reduce(0,+) / 576
        let meanY = y.map(Double.init).reduce(0,+) / 576
        var dot = 0.0, xx = 0.0, yy = 0.0
        for i in 0..<576 {
            let u = Double(x[i]) - meanX
            let v = Double(y[i]) - meanY
            dot += u * v
            xx += u * u
            yy += v * v
        }
        return dot > 0.82 * sqrt(xx * yy)
    }
}

struct Camera: UIViewControllerRepresentable {
    let kind: Mission
    let onValue: (String?) -> Void
    @Environment(\.dismiss) private var dismiss
    func makeCoordinator() -> Delegate { Delegate(self) }
    func makeUIViewController(context: Context) -> UIImagePickerController {
        let picker = UIImagePickerController()
        picker.sourceType = .camera
        picker.delegate = context.coordinator
        return picker
    }
    func updateUIViewController(_ controller: UIImagePickerController, context: Context) {}
    final class Delegate: NSObject, UINavigationControllerDelegate, UIImagePickerControllerDelegate {
        let owner: Camera
        init(_ owner: Camera) { self.owner = owner }
        func imagePickerControllerDidCancel(_ picker: UIImagePickerController) { owner.dismiss() }
        func imagePickerController(_ picker: UIImagePickerController,
                     didFinishPickingMediaWithInfo info: [UIImagePickerController.InfoKey: Any]) {
            let image = (info[.originalImage] as? UIImage)?.cgImage
            owner.onValue(image.flatMap { owner.kind == .hunt ? Fingerprint.color($0) :
                Fingerprint.value($0, barcode: owner.kind == .barcode) })
            owner.dismiss()
        }
    }
}
