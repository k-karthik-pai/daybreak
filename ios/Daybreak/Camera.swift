import SwiftUI
import Vision
import CryptoKit

enum Fingerprint {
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
            owner.onValue(image.flatMap { Fingerprint.value($0, barcode: owner.kind == .barcode) })
            owner.dismiss()
        }
    }
}
