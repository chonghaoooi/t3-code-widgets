// Generate the private setup QR locally with the Core Image filter built into macOS.
import CoreImage
import Foundation

let filter = CIFilter(name: "CIQRCodeGenerator")!
filter.setValue(Data(CommandLine.arguments[1].utf8), forKey: "inputMessage")
filter.setValue("M", forKey: "inputCorrectionLevel")
let code = filter.outputImage!
let white = CIImage(color: .white).cropped(to: code.extent.insetBy(dx: -4, dy: -4))
let image = code.composited(over: white).transformed(by: CGAffineTransform(scaleX: 14, y: 14))
let output = URL(fileURLWithPath: CommandLine.arguments[2])
try CIContext().writePNGRepresentation(of: image, to: output, format: .RGBA8,
                                       colorSpace: CGColorSpaceCreateDeviceRGB())
