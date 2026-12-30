import CoreML
import Foundation
import Vision

let png = FileHandle.standardInput.readDataToEndOfFile()
let request = VNRecognizeTextRequest()
request.recognitionLevel = .accurate
request.recognitionLanguages = ["ko-KR","en-US"]
request.usesLanguageCorrection = true
if #available(macOS 14, *) {
    for device in MLComputeDevice.allComputeDevices {
        if case .cpu = device { request.setComputeDevice(device, for: .main); break }
    }
} else {
    request.usesCPUOnly = true
}
DispatchQueue.global().asyncAfter(deadline: .now() + 45) { exit(2) }
try VNImageRequestHandler(data:png,options:[:]).perform([request])
for line in request.results ?? [] {
    guard let text = line.topCandidates(1).first?.string else { continue }
    let rect = line.boundingBox.intersection(CGRect(x:0,y:0,width:1,height:1))
    guard !rect.isEmpty else { continue }
    print("\(rect.minX)\t\(1-rect.maxY)\t\(rect.maxX)\t\(1-rect.minY)\t\(text)")
}
