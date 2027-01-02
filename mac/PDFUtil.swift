import SwiftUI
import PDFKit
import UniformTypeIdentifiers

/** The same catalogue, order and wording as the Android app. */
enum ToolGroup: String, CaseIterable {
    case organize = "정리", optimize = "최적화", convert = "변환·인식", edit = "편집·서명", secure = "보안·검토"
    var color: Color {
        switch self {
        case .organize: return Color(red:0.93,green:0.42,blue:0.30)
        case .optimize: return Color(red:0.44,green:0.65,blue:0.27)
        case .convert: return Color(red:0.77,green:0.60,blue:0.04)
        case .edit: return Color(red:0.66,green:0.40,blue:0.56)
        case .secure: return Color(red:0.29,green:0.47,blue:0.66)
        }
    }
}

enum Tool: String, CaseIterable, Identifiable {
    case merge, split, edit, rotate, batch, compress, images, jpg, photo, ocr
    case sign, watermark, number, crop, text, replace, correct, form, highlight, note, clearNotes
    case protect, unlock, redact, compare
    var id: String { rawValue }
    private var info: (ToolGroup, String, String, String) {
        switch self {
        case .merge: return (.organize,"PDF 합치기","square.stack","여러 PDF를 원하는 순서로 하나로 합칩니다.")
        case .split: return (.organize,"PDF 분할","scissors","원하는 쪽수 또는 범위로 나눠 ZIP으로 저장합니다.")
        case .edit: return (.organize,"페이지 구성","doc.on.doc","페이지를 골라 빼고, 순서를 바꾸고, 복제합니다.")
        case .rotate: return (.organize,"PDF 회전","rotate.right","선택한 페이지를 90도 단위로 돌립니다.")
        case .batch: return (.organize,"일괄 처리","square.stack.3d.up","각 파일에 같은 범위와 회전을 적용합니다.")
        case .compress: return (.optimize,"PDF 압축","arrow.down.right.and.arrow.up.left","큰 이미지를 다시 저장해 용량을 줄입니다.")
        case .images: return (.convert,"PDF → PNG","photo","페이지별 이미지를 ZIP으로 저장합니다.")
        case .jpg: return (.convert,"PDF → JPG","photo.on.rectangle","페이지별 JPG 사진을 ZIP으로 저장합니다.")
        case .photo: return (.convert,"사진 → PDF","camera","JPG·PNG 사진을 PDF로 만듭니다.")
        case .ocr: return (.convert,"OCR PDF","text.viewfinder","한글·영문을 인식해 검색 가능한 PDF로 만듭니다.")
        case .sign: return (.edit,"PDF에 서명","signature","직접 그린 서명이나 도장 이미지를 넣습니다.")
        case .watermark: return (.edit,"워터마크","drop","글자나 이미지를 옅게 덮습니다.")
        case .number: return (.edit,"페이지 번호","number","모든 쪽에 번호를 차례로 넣습니다.")
        case .crop: return (.edit,"PDF 자르기","crop","드래그한 영역만 보이게 여백을 잘라냅니다.")
        case .text: return (.edit,"텍스트 추가","textformat","선택 영역에 한 줄을 추가합니다.")
        case .replace: return (.edit,"본문 바꾸기","arrow.left.arrow.right","한 덩어리로 저장된 문구를 찾아 바꿉니다.")
        case .correct: return (.edit,"영역 글자 교체","pencil","영역을 흰색으로 지우고 글자를 넣습니다. 쪽이 이미지로 바뀝니다.")
        case .form: return (.edit,"입력 양식","rectangle.and.pencil.and.ellipsis","선택한 위치에 한 줄 입력란을 만듭니다.")
        case .highlight: return (.edit,"형광펜","highlighter","원하는 부분을 노란색으로 강조합니다.")
        case .note: return (.edit,"메모 추가","note.text","PDF 주석으로 메모를 남깁니다.")
        case .clearNotes: return (.edit,"주석 제거","eraser","메모와 형광펜을 지웁니다.")
        case .protect: return (.secure,"PDF 보호","lock","열 때 필요한 암호를 겁니다.")
        case .unlock: return (.secure,"PDF 잠금해제","lock.open","알고 있는 암호를 입력해 암호 없는 파일로 저장합니다.")
        case .redact: return (.secure,"개인정보 삭제","eye.slash","영역을 검게 지웁니다. 쪽이 이미지로 바뀝니다.")
        case .compare: return (.secure,"문서 비교","rectangle.split.2x1","두 파일의 달라진 부분을 빨갛게 표시합니다.")
        }
    }
    var group: ToolGroup { info.0 }
    var title: String { info.1 }
    var icon: String { info.2 }
    var hint: String { info.3 }
    var mode: String {
        switch self {
        case .merge,.edit,.rotate,.photo,.unlock: return "pdf"
        case .images: return "png"
        default: return rawValue
        }
    }
    var region: Bool { [.crop,.text,.correct,.note,.form,.highlight,.redact,.sign].contains(self) }
    var input: Bool { [.text,.correct,.note,.form].contains(self) }
    var zip: Bool { [.split,.images,.jpg,.batch].contains(self) }
}

struct Badge: View {
    let tool: Tool
    let size: CGFloat
    var body: some View {
        Image(systemName:tool.icon).font(.system(size:size*0.48,weight:.semibold)).foregroundStyle(.white)
            .frame(width:size,height:size).background(tool.group.color,in:RoundedRectangle(cornerRadius:size/4))
    }
}

struct SignaturePad: View {
    let use: (Data) -> Void
    @Environment(\.dismiss) private var dismiss
    @State private var strokes = [[CGPoint]]()
    @State private var drawing = false
    private let size = CGSize(width:520,height:220)
    private func path() -> Path {
        var path = Path()
        for stroke in strokes {
            guard let first = stroke.first else { continue }
            path.move(to:first); path.addLine(to:CGPoint(x:first.x+0.1,y:first.y))
            for point in stroke.dropFirst() { path.addLine(to:point) }
        }
        return path
    }
    private func png() -> Data? {
        let ink = path()
        let box = ink.boundingRect.insetBy(dx:-6,dy:-6).intersection(CGRect(origin:.zero,size:size))
        guard !strokes.isEmpty, box.width >= 1, box.height >= 1 else { return nil }
        let renderer = ImageRenderer(content:
            ink.offsetBy(dx:-box.minX,dy:-box.minY)
                .stroke(Color.black,style:StrokeStyle(lineWidth:3,lineCap:.round,lineJoin:.round))
                .frame(width:box.width,height:box.height))
        renderer.scale = 2
        guard let image = renderer.cgImage else { return nil }
        return NSBitmapImageRep(cgImage:image).representation(using:.png,properties:[:])
    }
    var body: some View {
        VStack(spacing:14) {
            Text("흰 칸에 서명하세요").font(.headline)
            path().stroke(Color.black,style:StrokeStyle(lineWidth:3,lineCap:.round,lineJoin:.round))
                .frame(width:size.width,height:size.height).background(Color.white)
                .contentShape(Rectangle()).border(.secondary)
                .gesture(DragGesture(minimumDistance:0).onChanged { event in
                    if !drawing { strokes.append([]); drawing = true }
                    strokes[strokes.count-1].append(event.location)
                }.onEnded { _ in drawing = false })
            HStack {
                Button("취소") { dismiss() }.keyboardShortcut(.cancelAction)
                Button("지우기") { strokes = [] }
                Button("사용") { if let data = png() { use(data) }; dismiss() }
                    .disabled(strokes.isEmpty).keyboardShortcut(.defaultAction)
            }
        }.padding(20)
    }
}

struct AreaPicker: View {
    let image: NSImage
    let apply: (String) -> Void
    @Environment(\.dismiss) private var dismiss
    @State private var rect = CGRect.zero
    var body: some View {
        VStack(spacing:15) {
            Text("첫 장에서 영역을 드래그하세요").font(.headline)
            Text("선택한 모든 페이지의 같은 위치에 적용합니다.").foregroundStyle(.secondary)
            GeometryReader { proxy in
                let scale = min(proxy.size.width/image.size.width,proxy.size.height/image.size.height)
                let w = image.size.width*scale, h = image.size.height*scale
                Image(nsImage:image).resizable().frame(width:w,height:h)
                    .overlay(alignment:.topLeading) {
                        Rectangle().fill(Color.blue.opacity(0.24)).border(.blue,width:2)
                            .frame(width:rect.width*w,height:rect.height*h)
                            .offset(x:rect.minX*w,y:rect.minY*h)
                    }.contentShape(Rectangle())
                    .gesture(DragGesture(minimumDistance:1).onChanged { event in
                        let endX=max(0,min(w,event.location.x)), endY=max(0,min(h,event.location.y))
                        let a=event.startLocation
                        rect=CGRect(x:min(a.x,endX)/w,y:min(a.y,endY)/h,width:abs(a.x-endX)/w,height:abs(a.y-endY)/h)
                    })
                    .frame(maxWidth:.infinity,maxHeight:.infinity)
            }
            HStack {
                Button("취소"){dismiss()}.keyboardShortcut(.cancelAction)
                Button("영역 적용"){
                    apply([rect.minX,rect.minY,min(1,rect.maxX),min(1,rect.maxY)].map{String(Double($0))}.joined(separator:","))
                    dismiss()
                }.disabled(rect.isEmpty).keyboardShortcut(.defaultAction)
            }
        }.padding(20).frame(width:620,height:620)
    }
}
struct PageEntry: Identifiable {
    let id = UUID()
    let page: Int
}

/** "3, 1-2" → 3,1,2. Invalid input gives an empty list. */
func parsePages(_ text: String, _ count: Int) -> [Int] {
    if text.trimmingCharacters(in:.whitespaces).isEmpty { return count > 0 ? Array(1...count) : [] }
    var result = [Int]()
    for token in text.split(separator:",",omittingEmptySubsequences:false) {
        let ends = token.split(separator:"-",omittingEmptySubsequences:false).map { Int($0.trimmingCharacters(in:.whitespaces)) }
        guard ends.count <= 2, let a = ends.first ?? nil, let b = ends.last ?? nil,
              min(a,b) >= 1, max(a,b) <= count else { return [] }
        result += stride(from:a,through:b,by:a <= b ? 1 : -1)
        if result.count > 10000 { return [] }
    }
    return result
}

/** 1,2,3,5,5 → "1-3,5,5". */
func pageExpression(_ pages: [Int]) -> String {
    var parts = [String](), i = 0
    while i < pages.count {
        var end = i
        while end+1 < pages.count && pages[end+1] == pages[end]+1 { end += 1 }
        parts.append(end > i ? "\(pages[i])-\(pages[end])" : "\(pages[i])")
        i = end+1
    }
    return parts.joined(separator:",")
}

/** Thumbnails of the loaded pages: pick, remove, copy and move them instead of typing numbers. */
struct PageOrganizer: View {
    let document: PDFDocument
    let apply: ([Int]) -> Void
    @Environment(\.dismiss) private var dismiss
    @State private var entries: [PageEntry]
    @State private var picked = Set<UUID>()
    init(document: PDFDocument, pages: [Int], apply: @escaping ([Int]) -> Void) {
        self.document = document; self.apply = apply
        _entries = State(initialValue:pages.map { PageEntry(page:$0) })
    }
    private func move(_ step: Int) {
        let order = step < 0 ? Array(entries.indices) : entries.indices.reversed()
        for i in order {
            let j = i+step
            if entries.indices.contains(j), picked.contains(entries[i].id), !picked.contains(entries[j].id) { entries.swapAt(i,j) }
        }
    }
    var body: some View {
        VStack(spacing:12) {
            Text("\(entries.count)쪽" + (picked.isEmpty ? "  ·  눌러서 선택" : "  ·  \(picked.count)쪽 선택")).font(.headline)
            ScrollView {
                LazyVGrid(columns:[GridItem(.adaptive(minimum:120),spacing:12)],spacing:12) {
                    ForEach(entries) { entry in
                        let on = picked.contains(entry.id)
                        Button {
                            if on { picked.remove(entry.id) } else { picked.insert(entry.id) }
                        } label: {
                            VStack {
                                if let page = document.page(at:entry.page-1) {
                                    Image(nsImage:page.thumbnail(of:NSSize(width:260,height:320),for:.cropBox))
                                        .resizable().scaledToFit().frame(height:150)
                                }
                                Text("\(entry.page)쪽").font(.caption)
                            }.padding(8).frame(maxWidth:.infinity)
                            .background(on ? Color.blue.opacity(0.16) : Color.white,in:RoundedRectangle(cornerRadius:10))
                            .overlay(RoundedRectangle(cornerRadius:10).stroke(on ? Color.blue : Color.gray.opacity(0.3),lineWidth:on ? 3 : 1))
                            .contentShape(Rectangle())
                        }.buttonStyle(.plain)
                    }
                }.padding(4)
            }
            HStack {
                Button("전체") { picked = picked.count == entries.count ? [] : Set(entries.map(\.id)) }
                Button("◀ 앞으로") { move(-1) }.disabled(picked.isEmpty)
                Button("뒤로 ▶") { move(1) }.disabled(picked.isEmpty)
                Button("복제") {
                    for i in entries.indices.reversed() where picked.contains(entries[i].id) && entries.count < 10000 {
                        entries.insert(PageEntry(page:entries[i].page),at:i+1)
                    }
                }.disabled(picked.isEmpty)
                Button("삭제") { entries.removeAll { picked.contains($0.id) }; picked = [] }
                    .disabled(picked.isEmpty).keyboardShortcut(.delete,modifiers:[])
                Spacer()
                Button("취소") { dismiss() }.keyboardShortcut(.cancelAction)
                Button("적용") { apply(entries.map(\.page)); dismiss() }
                    .disabled(entries.isEmpty).keyboardShortcut(.defaultAction)
            }
        }.padding(18).frame(width:760,height:600)
    }
}

struct Source: Identifiable {
    let id = UUID()
    let url: URL
    let count: Int
    let password: String
}
struct Viewer: NSViewRepresentable {
    let document: PDFDocument
    func makeNSView(context: Context) -> PDFView {
        let v = PDFView()
        v.autoScales = true
        v.displayMode = .singlePageContinuous
        v.backgroundColor = .clear
        return v
    }
    func updateNSView(_ view: PDFView, context: Context) {
        if view.document !== document { view.document = document; view.autoScales = true }
    }
}
struct EngineError: LocalizedError {
    let message: String
    let needsPassword: Bool
    var errorDescription: String? { message }
}

func execute(_ mode: String, _ paths: [URL], _ passwords: [String] = [], _ range: String = "", _ angle: Int = 0,
             _ region: String = "", _ text: String = "", _ stamp: Data? = nil) throws -> Data {
    let dir = Bundle.main.resourceURL!
    let run = Process(), pipe = Pipe(), input = Pipe()
    // A file, so that library warnings can never fill a pipe and stall the engine.
    let log = FileManager.default.temporaryDirectory.appendingPathComponent("pdfutil-\(UUID().uuidString).log")
    FileManager.default.createFile(atPath:log.path,contents:nil)
    defer { try? FileManager.default.removeItem(at:log) }
    run.executableURL = dir.appendingPathComponent("jre/bin/java")
    let helper = Bundle.main.executableURL!.deletingLastPathComponent().appendingPathComponent("Recognize")
    run.arguments = ["-Djava.awt.headless=true","-Dpdfutil.ocr="+helper.path,"-cp",dir.path+"/engine/*","pdfutil.Cli",mode,range,String(angle)] + paths.map(\.path)
    run.standardInput = input
    run.standardOutput = pipe
    run.standardError = try FileHandle(forWritingTo:log)
    try run.run()
    let oneLine = { (value: String) in value.replacingOccurrences(of:"\n",with:" ").replacingOccurrences(of:"\r",with:" ") }
    let settings = [region, text, stamp?.base64EncodedString() ?? ""] + passwords
    try input.fileHandleForWriting.write(contentsOf:Data((settings.map(oneLine).joined(separator:"\n")+"\n").utf8))
    try input.fileHandleForWriting.close()
    let result = pipe.fileHandleForReading.readDataToEndOfFile()
    run.waitUntilExit()
    guard run.terminationStatus == 0, !result.isEmpty else {
        let lines = (try? String(contentsOf:log,encoding:.utf8))?.split(separator:"\n") ?? []
        throw EngineError(message:lines.last.map(String.init) ?? "문서를 처리하지 못했습니다.",
                          needsPassword:run.terminationStatus == 3)
    }
    return result
}

func askPassword(_ title: String) -> String? {
    let alert = NSAlert()
    alert.messageText = title
    let field = NSSecureTextField(frame:NSRect(x:0,y:0,width:240,height:24))
    alert.accessoryView = field
    alert.addButton(withTitle:"확인")
    alert.addButton(withTitle:"취소")
    alert.window.initialFirstResponder = field
    return alert.runModal() == .alertFirstButtonReturn && !field.stringValue.isEmpty ? field.stringValue : nil
}

struct Workspace: View {
    @State private var tool: Tool?
    @State private var items = [Source]()
    @State private var category = "전체"
    @State private var perRange = false
    @State private var chunk = "1"
    @State private var place = "bottom-center"
    @State private var firstNumber = "1"
    @State private var range = ""
    @State private var angle = 0
    @State private var preview: PDFDocument?
    @State private var original: PDFDocument?
    @State private var previewNote = ""
    @State private var busy = false
    @State private var message = "모든 문서를 이 Mac에서 처리합니다."
    @State private var failure: String?
    @State private var dropping = false
    @State private var box = ""
    @State private var find = ""
    @State private var content = ""
    @State private var confirm = ""
    @State private var stamp: Data?
    @State private var level = "medium"
    @State private var opacity = "0.3"
    @State private var areaImage: NSImage?
    @State private var choosingArea = false
    @State private var drawingSignature = false
    @State private var saved: [String] = UserDefaults.standard.stringArray(forKey:"savedFiles") ?? []
    @State private var organizing: PDFDocument?
    @State private var organizingPages = [Int]()
    @State private var choosingPages = false
    @State private var finished: String?
    @State private var allSaved = false
    private var count: Int { items.reduce(0) { $0+$1.count } }

    func organize() {
        guard !busy, !items.isEmpty else { return }
        let pages = parsePages(range,count)
        guard !pages.isEmpty else { failure = "1~\(count) 사이의 페이지를 입력하세요. 예: 1, 3-5"; return }
        let paths = items.map(\.url), passwords = items.map(\.password), degrees = angle
        busy = true
        Task {
            defer { busy = false }
            do {
                let data = try await Task.detached { try execute("pdf",paths,passwords,"",degrees) }.value
                organizing = PDFDocument(data:data); organizingPages = pages
                choosingPages = organizing != nil
            } catch { failure = error.localizedDescription }
        }
    }

    /** The tools this person has actually used, most used first. */
    private var frequent: [Tool] {
        let usage = UserDefaults.standard.dictionary(forKey:"usage") as? [String:Int] ?? [:]
        return Array(Tool.allCases.filter { (usage[$0.rawValue] ?? 0) > 0 }
            .sorted { usage[$0.rawValue]! > usage[$1.rawValue]! }.prefix(5))
    }

    func add(_ urls: [URL]) {
        guard !urls.isEmpty, !busy else { return }
        busy = true
        Task {
            defer { busy = false }
            var incoming = [Source]()
            for url in urls {
                var password = "", title = url.lastPathComponent + " 의 암호"
                while true {
                    do {
                        let used = password
                        let data = try await Task.detached { try execute("count",[url],[used]) }.value
                        guard let n = Int(String(decoding:data,as:UTF8.self)) else { throw EngineError(message:"파일을 읽지 못했습니다.",needsPassword:false) }
                        incoming.append(Source(url:url,count:n,password:password))
                        break
                    } catch let error as EngineError where error.needsPassword {
                        if !password.isEmpty { title = error.message }
                        guard let typed = askPassword(title) else { break }
                        password = typed
                    } catch {
                        failure = url.lastPathComponent + ": " + error.localizedDescription
                        break
                    }
                }
            }
            if !incoming.isEmpty {
                box = ""; items += incoming
                busy = false
                generate(original:true)
            }
        }
    }
    func choose() {
        let p = NSOpenPanel()
        p.allowsMultipleSelection = true
        p.allowedContentTypes = tool == .photo ? [.jpeg,.png] : [.pdf,.png,.jpeg]
        if p.runModal() == .OK { add(p.urls) }
    }
    func chooseStamp() {
        let p = NSOpenPanel()
        p.allowedContentTypes = [.jpeg,.png]
        guard p.runModal() == .OK, let url = p.url else { return }
        guard let data = try? Data(contentsOf:url), data.count <= 10*1024*1024 else {
            failure = "10MB 이하의 JPG·PNG 이미지를 선택하세요."; return
        }
        stamp = data; preview = nil
    }
    func selectArea() {
        guard !busy,!items.isEmpty else {return}
        let paths = items.map(\.url), passwords = items.map(\.password), spec = range, degrees = angle
        // Signing draws on the first chosen page, which need not be the first output page.
        let target = tool == .sign ? Int(content.split(whereSeparator:{ ",- ".contains($0) }).first ?? "1") ?? 1 : 1
        busy = true
        Task {
            defer {busy = false}
            do {
                let data = try await Task.detached {try execute("pdf",paths,passwords,spec,degrees)}.value
                guard let page = PDFDocument(data:data)?.page(at:target-1) else {
                    failure = "서명할 쪽 번호를 확인하세요."; return
                }
                areaImage = page.thumbnail(of:NSSize(width:1100,height:1100),for:.cropBox)
                choosingArea = true
            } catch {failure = error.localizedDescription}
        }
    }
    func generate(save: Bool = false,original:Bool = false) {
        guard let tool, !items.isEmpty, !busy else { return }
        if !original {
            if tool == .compare && items.count != 2 { message="비교할 원본과 수정본 두 개를 추가하세요."; return }
            if tool == .sign && stamp == nil { message="서명을 그리거나 이미지를 선택하세요."; return }
            if tool == .watermark && stamp == nil && content.trimmingCharacters(in:.whitespaces).isEmpty { message="워터마크 글자나 이미지를 넣으세요."; return }
            if tool == .protect && save && (content.count < 4 || content != confirm) {
                message = content.count < 4 ? "암호를 4자 이상 입력하세요." : "두 암호가 서로 다릅니다."; return
            }
            if tool.region && box.isEmpty { selectArea(); return }
            if content.count>512 || find.count>512 { message="한 번에 512자까지 입력하세요."; return }
        }
        let paths = items.map(\.url), passwords = items.map(\.password), degrees = angle, image = stamp
        let region = tool == .number ? place : tool == .replace ? find : tool == .watermark ? opacity : box
        if save && tool == .split && outputFiles == nil { failure = splitSummary; return }
        let text = tool == .number ? firstNumber : tool == .split ? (perRange ? "0" : chunk) : (tool == .compress ? level : content)
        let spec = original ? "" : tool == .batch && !save ? "" : range
        let turn = original ? 0 : degrees
        // Encrypted and zipped results cannot be shown, so their preview is the plain pages.
        let mode = original || (!save && (tool.zip || tool == .protect)) ? "pdf" : tool.mode
        var destination: URL?
        if save {
            let panel = NSSavePanel()
            panel.allowedContentTypes = !tool.zip ? [.pdf] : [.zip]
            panel.nameFieldStringValue = !tool.zip ? "결과.pdf" : "페이지.zip"
            guard panel.runModal() == .OK, let url = panel.url else { return }
            guard !FileManager.default.fileExists(atPath:url.path) else {
                message = "기존 파일 보호를 위해 새 이름을 입력하세요."; return
            }
            destination = url
        }
        if save {
            var usage = UserDefaults.standard.dictionary(forKey:"usage") as? [String:Int] ?? [:]
            usage[tool.rawValue,default:0] += 1
            UserDefaults.standard.set(usage,forKey:"usage")
        }
        busy = true
        Task {
            defer { busy = false }
            do {
                let data = try await Task.detached { try execute(mode,paths,passwords,spec,turn,region,text,image) }.value
                if let dest = destination {
                    try data.write(to:dest,options:.withoutOverwriting)
                    message = "저장 완료   " + dest.lastPathComponent
                    if tool == .compress {
                        let before = try await Task.detached { try execute("pdf",paths,passwords,spec,degrees) }.value.count
                        let size = { (n: Int) in ByteCountFormatter.string(fromByteCount:Int64(n),countStyle:.file) }
                        message += data.count < before ? "  \(size(before)) → \(size(data.count))" : "  (더 줄일 이미지가 없습니다)"
                    }
                    if tool != .protect && passwords.contains(where:{ !$0.isEmpty }) { message += "  · 저장본에는 암호가 없습니다." }
                    saved = Array(([dest.path] + saved.filter { $0 != dest.path }).prefix(30))
                    UserDefaults.standard.set(saved,forKey:"savedFiles")
                    if !tool.zip && tool != .protect { preview = PDFDocument(data:data) }
                    finished = dest.path
                } else {
                    if original { self.original = PDFDocument(data:data); message = "원본 \(self.original?.pageCount ?? 0)쪽" }
                    else { preview = PDFDocument(data:data); previewNote = "\(preview?.pageCount ?? 0)쪽" }
                }
            } catch { failure = error.localizedDescription }
        }
    }
    /** Everything the result depends on; a change redraws the result preview. */
    private var previewKey: String {
        [tool?.rawValue ?? "", items.map(\.id.uuidString).joined(), range, String(angle), box, find, content,
         String(stamp?.hashValue ?? 0), level, opacity, place, firstNumber, chunk, String(perRange)].joined(separator:"\u{1}")
    }
    /** What still has to be chosen before there is a result. */
    private var missing: String? {
        guard let tool else { return nil }
        if tool == .compare && items.count != 2 { return "원본과 수정본 두 파일을 추가하세요." }
        if tool == .sign && stamp == nil { return "서명을 그리거나 이미지를 고르면 표시됩니다." }
        if tool == .watermark && stamp == nil && content.trimmingCharacters(in:.whitespaces).isEmpty { return "워터마크 글자나 이미지를 넣으면 표시됩니다." }
        if tool.region && box.isEmpty { return "영역을 지정하면 표시됩니다." }
        if tool == .replace && find.isEmpty { return "찾을 문구를 입력하면 표시됩니다." }
        if [.text,.correct,.note].contains(tool) && content.trimmingCharacters(in:.whitespaces).isEmpty { return "내용을 입력하면 표시됩니다." }
        return nil
    }
    /** Runs shortly after the last change and leaves the controls usable. */
    func refreshResult() async {
        preview = nil
        guard let tool, !items.isEmpty else { previewNote = ""; return }
        if let missing { previewNote = missing; return }
        previewNote = "만드는 중…"
        do { try await Task.sleep(nanoseconds:600_000_000) } catch { return }
        let paths = items.map(\.url), passwords = items.map(\.password), degrees = angle, image = stamp
        // These only package or protect pages, so the pages themselves are the result.
        let plain = tool.mode == "pdf" || tool.zip || tool == .protect || tool == .ocr
        let mode = plain ? "pdf" : tool.mode
        let region = tool == .number ? place : tool == .replace ? find : tool == .watermark ? opacity : box
        let text = tool == .number ? firstNumber : tool == .compress ? level : content
        var spec = tool == .batch ? "" : range
        var note = ""
        // Tools that turn pages into pictures are slow, so only the first pages are shown.
        if [.compare,.redact,.correct].contains(tool) {
            let chosen = parsePages(range,count)
            if chosen.count > 3 { spec = pageExpression(Array(chosen.prefix(3))); note = "앞 3쪽 · " }
        }
        let scope = spec
        do {
            let data = try await Task.detached { try execute(mode,paths,passwords,scope,degrees,region,plain ? "" : text,image) }.value
            if Task.isCancelled { return }
            preview = PDFDocument(data:data)
            note += "\(preview?.pageCount ?? 0)쪽"
            if tool == .split { note = splitSummary + "  ·  " + note }
            if tool == .protect { note += "  ·  저장할 때 암호를 겁니다." }
            if tool == .ocr { note += "  ·  글자 인식은 저장할 때 합니다." }
            previewNote = note
        } catch {
            if !Task.isCancelled { previewNote = error.localizedDescription }
        }
    }
    func rearrange(_ i: Int, _ delta: Int) {
        if delta == 0 { items.remove(at:i) } else { items.swapAt(i,i+delta) }
        box = ""; range = ""
        message = "파일 순서에 맞춰 페이지 번호를 갱신했습니다."
        if items.isEmpty { preview = nil } else { generate(original:true) }
    }
    func open(_ next: Tool?) {
        guard !busy else { return }
        if next != tool { box = ""; find = ""; content = ""; confirm = ""; stamp = nil; preview = nil }
        tool = next
        if next != nil && !items.isEmpty { generate(original:true) }
    }

    /** Size and the time the file was last written. */
    func details(_ path: String) -> String {
        guard let info = try? FileManager.default.attributesOfItem(atPath:path),
              let size = info[.size] as? Int64, let time = info[.modificationDate] as? Date else { return "파일 없음" }
        return ByteCountFormatter.string(fromByteCount:size,countStyle:.file) + "  ·  "
            + time.formatted(date:.abbreviated,time:.shortened)
    }
    var savedList: some View {
        VStack(alignment:.leading,spacing:8) {
            Text("저장한 파일").font(.headline)
            if saved.isEmpty { Text("새로 저장한 파일이 여기에 표시됩니다.").font(.callout).foregroundStyle(.secondary) }
            ForEach(tool == nil && !allSaved ? Array(saved.prefix(3)) : saved,id:\.self) { path in
                HStack {
                    Button {
                        if !NSWorkspace.shared.open(URL(fileURLWithPath:path)) { message = "파일을 찾을 수 없습니다." ; failure = message }
                    } label: {
                        Label {
                            VStack(alignment:.leading,spacing:2) {
                                Text(URL(fileURLWithPath:path).lastPathComponent).lineLimit(1).truncationMode(.middle)
                                Text(details(path)).font(.caption).foregroundStyle(.secondary)
                            }
                        } icon: { Image(systemName:"doc.text") }
                        .frame(maxWidth:.infinity,alignment:.leading).contentShape(Rectangle())
                    }.buttonStyle(.plain).help(path)
                    ShareLink(item:URL(fileURLWithPath:path)) { Image(systemName:"square.and.arrow.up") }
                        .buttonStyle(.borderless).help("공유")
                    Button {
                        NSWorkspace.shared.activateFileViewerSelecting([URL(fileURLWithPath:path)])
                    } label: { Image(systemName:"folder") }.buttonStyle(.borderless).help("Finder에서 보기")
                    Button {
                        saved.removeAll { $0 == path }; UserDefaults.standard.set(saved,forKey:"savedFiles")
                    } label: { Image(systemName:"xmark") }.buttonStyle(.borderless).help("목록에서 지우기")
                }
            }
            if tool == nil && !allSaved && saved.count > 3 {
                Button("모두 보기 (\(saved.count))") { allSaved = true }.buttonStyle(.link)
            }
        }.padding(14).background(.background,in:RoundedRectangle(cornerRadius:12))
    }
    private var outputFiles: Int? {
        let n = parsePages(range,count).count
        guard n>0, n<=10000 else {return nil}
        if perRange {
            guard !range.trimmingCharacters(in:.whitespaces).isEmpty else {return nil}
            return range.split(separator:",").count
        }
        guard let amount=Int(chunk), (1...10000).contains(amount) else {return nil}
        return (n+amount-1)/amount
    }
    private var splitSummary: String {
        if count==0 {return "파일을 추가하면 결과 개수가 표시됩니다."}
        if let files=outputFiles {return "PDF \(files)개를 ZIP 하나로 저장합니다."}
        if perRange {return "쉼표로 구분한 범위를 입력하세요. 예시  1-3, 4-6"}
        return "파일당 쪽수(1~10,000)와 페이지 범위를 확인하세요."
    }
    var home: some View {
        ScrollView {
            VStack(alignment:.leading,spacing:12) {
                Label("PDF Util",systemImage:"doc.fill").font(.largeTitle.bold()).foregroundStyle(.blue)
                Text("무엇을 할까요? 모든 문서는 기기에서만 처리합니다.").foregroundStyle(.secondary)
                Button(action:choose) {
                    Label("파일 열기… (여기로 끌어다 놓아도 됩니다)",systemImage:"folder.badge.plus")
                        .font(.headline).padding(.vertical,6).frame(maxWidth:.infinity)
                }.buttonStyle(.borderedProminent).controlSize(.large).keyboardShortcut("o")
                if !items.isEmpty {
                    HStack {
                        Text("불러온 파일 \(items.count)개 (\(items.map { $0.url.lastPathComponent }.joined(separator:", "))) · 작업을 고르세요.")
                            .lineLimit(2).foregroundStyle(.blue)
                        Button("비우기") { items = []; range = ""; angle = 0; preview = nil }
                    }
                }
                Picker("도구 분류",selection:$category) {
                    Text("전체").tag("전체")
                    ForEach(ToolGroup.allCases,id:\.self){ group in
                        Text(group.rawValue).tag(group.rawValue)
                    }
                }.pickerStyle(.segmented).labelsHidden().controlSize(.large).padding(.top,6)
                if category == "전체" && !saved.isEmpty { savedList }
                if category == "전체" && !frequent.isEmpty { section("자주 쓰는 작업",frequent) }
                ForEach(ToolGroup.allCases,id:\.self) { group in
                    if category == "전체" || category == group.rawValue {
                        section(group.rawValue,Tool.allCases.filter { $0.group == group })
                    }
                }
            }.padding(26)
        }.background(Color.secondary.opacity(0.06))
        .dropDestination(for:URL.self) { urls,_ in add(urls); return true }
    }
    @ViewBuilder func section(_ title: String, _ tools: [Tool]) -> some View {
        Text(title).font(.headline).foregroundStyle(.secondary).padding(.top,10)
        LazyVGrid(columns:[GridItem(.adaptive(minimum:180),spacing:12)],spacing:12) {
            ForEach(tools) { item in
                Button { open(item) } label: {
                    VStack(alignment:.leading,spacing:9) {
                        Badge(tool:item,size:42)
                        Text(item.title).font(.headline)
                        Text(item.hint).font(.caption).foregroundStyle(.secondary).multilineTextAlignment(.leading)
                    }.padding(15).frame(maxWidth:.infinity,minHeight:136,alignment:.topLeading)
                    .background(.background,in:RoundedRectangle(cornerRadius:14))
                    .overlay(RoundedRectangle(cornerRadius:14).stroke(.quaternary))
                    .contentShape(Rectangle())
                }.buttonStyle(.plain)
            }
        }
    }
    var sidebar: some View {
        VStack(alignment:.leading,spacing:8) {
            Button { open(nil) } label: { Label("홈",systemImage:"chevron.left").font(.headline) }.buttonStyle(.plain).foregroundStyle(.blue)
            ScrollView { VStack(alignment:.leading,spacing:1) {
                ForEach(ToolGroup.allCases,id:\.self) { group in
                    Text(group.rawValue).font(.caption.bold()).foregroundStyle(.secondary).padding(.top,9).padding(.leading,6)
                    ForEach(Tool.allCases.filter { $0.group == group }) { item in
                        Button { open(item) } label: {
                            HStack(spacing:8) { Badge(tool:item,size:22); Text(item.title) }
                                .frame(maxWidth:.infinity,alignment:.leading).padding(.horizontal,6).padding(.vertical,4)
                                .background(tool == item ? Color.blue.opacity(0.13) : .clear,in:RoundedRectangle(cornerRadius:8))
                                .contentShape(Rectangle())
                        }.buttonStyle(.plain)
                    }
                }
            }}
            Label("기기 내 처리",systemImage:"lock.shield").font(.caption).foregroundStyle(.secondary)
        }.padding(14).frame(width:196).background(.thinMaterial)
    }
    var fileList: some View {
        VStack(spacing:10) {
            HStack {
                Text("원본 \(items.count)개  ·  \(count)쪽").font(.headline)
                Spacer()
                Button("파일 추가…",action:choose).keyboardShortcut("o")
            }
            if items.isEmpty {
                Button(action:choose) {
                    VStack(spacing:12) {
                        Image(systemName:"folder.badge.plus").font(.system(size:34)).foregroundStyle(.blue)
                        Text("파일을 놓거나 클릭해서 선택").font(.headline)
                        Text("PDF  ·  JPG  ·  PNG").font(.caption).foregroundStyle(.secondary)
                    }.frame(maxWidth:.infinity,maxHeight:.infinity)
                    .background(Color.blue.opacity(dropping ? 0.12 : 0.04))
                    .overlay(RoundedRectangle(cornerRadius:14).stroke(.blue.opacity(0.45),style:StrokeStyle(lineWidth:1,dash:[5])))
                }.buttonStyle(.plain)
            } else {
                ScrollView {
                    ForEach(Array(items.enumerated()),id:\.element.id) { i,item in
                        HStack {
                            Image(systemName:"doc.text.fill").foregroundStyle(.blue)
                            VStack(alignment:.leading) {
                                Text(item.url.lastPathComponent).lineLimit(1).truncationMode(.middle)
                                let start = items.prefix(i).reduce(1){$0+$1.count}
                                Text("\(start)–\(start+item.count-1)쪽").font(.caption).foregroundStyle(.secondary)
                            }
                            Spacer()
                            Button { rearrange(i,-1) } label:{Image(systemName:"chevron.up")}.disabled(i==0).help("위로")
                            Button { rearrange(i,1) } label:{Image(systemName:"chevron.down")}.disabled(i+1==items.count).help("아래로")
                            Button { rearrange(i,0) } label:{Image(systemName:"xmark.circle")}.help("목록에서 제거")
                        }.buttonStyle(.borderless).padding(10).background(.quaternary.opacity(0.5),in:RoundedRectangle(cornerRadius:9))
                    }
                }
            }
        }.dropDestination(for:URL.self) { urls,_ in add(urls); return true } isTargeted:{ dropping = $0 }
    }
    @ViewBuilder func options(_ tool: Tool) -> some View {
        if tool == .split {
            Picker("분할 방식",selection:$perRange) {
                Text("쪽수로 나누기").tag(false)
                Text("범위별로 나누기").tag(true)
            }.pickerStyle(.segmented).labelsHidden()
            if !perRange {
                HStack {
                    Text("파일당")
                    TextField("쪽수",text:$chunk).textFieldStyle(.roundedBorder).frame(width:65)
                    Text("쪽")
                    Spacer()
                }
            }
            Text(splitSummary).font(.callout).foregroundStyle(.blue)
        }
        if tool == .number {
            Picker("위치",selection:$place) {
                Text("아래 가운데").tag("bottom-center"); Text("아래 오른쪽").tag("bottom-right"); Text("아래 왼쪽").tag("bottom-left")
                Text("위 가운데").tag("top-center"); Text("위 오른쪽").tag("top-right"); Text("위 왼쪽").tag("top-left")
            }.onChange(of:place) { _ in preview = nil }
            HStack {
                Text("시작 번호")
                TextField("1",text:$firstNumber).textFieldStyle(.roundedBorder).frame(width:80)
                    .onChange(of:firstNumber) { _ in preview = nil }
                Spacer()
            }
        }
        if tool == .replace {
            TextField("찾을 문구",text:$find).textFieldStyle(.roundedBorder)
            TextField("바꿀 문구",text:$content).textFieldStyle(.roundedBorder)
        }
        if tool == .protect {
            SecureField("새 암호 (4자 이상)",text:$content).textFieldStyle(.roundedBorder)
            SecureField("암호 다시 입력",text:$confirm).textFieldStyle(.roundedBorder)
        }
        if tool == .compress {
            Picker("화질",selection:$level) {
                Text("보통").tag("medium"); Text("작게 (화질 낮음)").tag("small"); Text("고화질").tag("high")
            }.pickerStyle(.segmented)
        }
        if tool == .watermark {
            TextField("워터마크 글자 (이미지만 쓰려면 비움)",text:$content).textFieldStyle(.roundedBorder)
            Picker("진하기",selection:$opacity) {
                Text("옅게").tag("0.15"); Text("보통").tag("0.3"); Text("진하게").tag("0.5")
            }.pickerStyle(.segmented)
        }
        if tool == .sign || tool == .watermark {
            HStack {
                if tool == .sign { Button("직접 그리기…") { drawingSignature = true } }
                Button("이미지 선택…",action:chooseStamp)
                if let stamp, let image = NSImage(data:stamp) {
                    Image(nsImage:image).resizable().scaledToFit().frame(height:36).background(Color.white)
                    Button { self.stamp = nil; preview = nil } label: { Image(systemName:"xmark.circle") }.buttonStyle(.borderless)
                }
            }
        }
        if tool == .sign {
            TextField("서명할 쪽 (비우면 전체)",text:$content).textFieldStyle(.roundedBorder)
        }
        if tool.region {
            Button(box.isEmpty ? "첫 장에서 영역 지정…" : "영역 다시 지정…"){selectArea()}.disabled(items.isEmpty)
            if tool != .sign { Text("선택한 모든 쪽에 같은 영역을 적용합니다.").font(.caption).foregroundStyle(.secondary) }
            if tool.input {
                TextField(tool == .form ? "초기값 (선택 사항)" : "입력할 내용",text:$content).textFieldStyle(.roundedBorder)
                    .onChange(of:content){_ in preview = nil}
            }
        }
    }
    func previewPane(_ title: String, _ document: PDFDocument?, _ note: String) -> some View {
        VStack(spacing:6) {
            Text(title).font(.headline)
            Text(note).font(.caption).foregroundStyle(.secondary).lineLimit(3).multilineTextAlignment(.center)
            if let document { Viewer(document:document) }
            else {
                Spacer()
                Image(systemName:"doc.richtext").font(.system(size:40)).foregroundStyle(.tertiary)
                Spacer()
            }
        }.frame(maxWidth:.infinity)
    }
    /** Only the large picker until there is a file. */
    func startView(_ tool: Tool) -> some View {
        VStack(spacing:18) {
            Badge(tool:tool,size:64)
            Text(tool.title).font(.system(size:30,weight:.bold))
            Text(tool.hint).foregroundStyle(.secondary)
            Button(action:choose) {
                Text(tool == .photo ? "사진 선택" : "PDF 파일 선택").font(.title2.bold())
                    .padding(.horizontal,48).padding(.vertical,14)
            }.buttonStyle(.borderedProminent).controlSize(.large).keyboardShortcut("o").padding(.top,8)
            Text(tool == .compare ? "원본과 수정본 두 개를 선택하거나 여기로 끌어다 놓으세요."
                 : "또는 파일을 여기로 끌어다 놓으세요.").foregroundStyle(.secondary)
            if busy { ProgressView() }
        }.frame(maxWidth:.infinity,maxHeight:.infinity)
        .background(Color.blue.opacity(dropping ? 0.1 : 0))
        .dropDestination(for:URL.self) { urls,_ in add(urls); return true } isTargeted:{ dropping = $0 }
    }
    func toolView(_ tool: Tool) -> some View {
        HStack(spacing:0) {
            sidebar
            Divider()
            if items.isEmpty { startView(tool) } else {
            VStack(alignment:.leading,spacing:15) {
                HStack(spacing:10) { Badge(tool:tool,size:32); Text(tool.title).font(.system(size:25,weight:.bold)) }
                Text(tool.hint + (tool == .sign ? " 인증서 전자서명은 아닙니다." : tool == .crop ? " 가려진 부분은 파일에 남으므로 지울 때는 개인정보 삭제를 쓰세요." : "")).foregroundStyle(.secondary)
                fileList.frame(minHeight:110)
                options(tool)
                Divider()
                HStack {
                    Text("페이지").bold()
                    TextField(tool == .split && perRange ? "예시  1-3, 4-6" : "전체 페이지",text:$range).textFieldStyle(.roundedBorder)
                        .onChange(of:range) { _ in preview = nil; box = "" }
                    Button { angle = (angle+90)%360; box = ""; generate(original:true) } label:{Label("\(angle)°",systemImage:"rotate.right")}
                }
                HStack {
                    Text("예시  3, 1-2, 3   ·   순서 지정과 복제 가능").font(.caption).foregroundStyle(.secondary)
                    Spacer()
                    if tool != .batch && tool != .compare && !(tool == .split && perRange) {
                        Button(action:organize) { Label("페이지 보며 고르기",systemImage:"square.grid.2x2") }.disabled(items.isEmpty)
                    }
                }
                HStack {
                    Button("초기화"){ perRange = false; chunk = "1"; items = []; box = ""; find = ""; content = ""; confirm = ""; stamp = nil; range = ""; angle = 0; preview = nil; message = "파일을 추가하세요." }
                    Spacer()
                    Button(tool == .split ? "분할한 PDF 저장…" : (!tool.zip ? "PDF 저장…" : "ZIP 저장…")){ generate(save:true) }
                        .keyboardShortcut("s").buttonStyle(.borderedProminent).controlSize(.large)
                }.disabled(items.isEmpty)
            }.padding(24).frame(minWidth:380,idealWidth:410,maxWidth:500)
            Divider()
            VStack {
                HStack(alignment:.top,spacing:14) {
                    previewPane("원본 미리보기",original,original.map { "\($0.pageCount)쪽" } ?? "")
                    previewPane("결과 미리보기",preview,previewNote)
                }
                HStack {
                    if busy { ProgressView().controlSize(.small) }
                    Text(busy ? "문서 처리 중…" : message).font(.callout).foregroundStyle(.secondary).lineLimit(2)
                }
                ScrollView { savedList }.frame(maxHeight:150)
            }.padding(18).frame(minWidth:310,maxWidth:.infinity).background(Color.secondary.opacity(0.07))
            }
        }
    }
    var body: some View {
        Group {
            if let tool { toolView(tool) } else { home }
        }.disabled(busy).frame(minWidth:900,minHeight:600)
        .task(id:previewKey) { await refreshResult() }
        .sheet(isPresented:$choosingArea) {
            if let image=areaImage { AreaPicker(image:image){ value in
                box=value;preview=nil
            }}
        }
        .sheet(isPresented:$choosingPages) {
            if let document = organizing { PageOrganizer(document:document,pages:organizingPages) { pages in
                let chosen = pageExpression(pages)
                range = chosen == pageExpression(Array(1...max(1,count))) ? "" : chosen
                message = "페이지를 정했습니다."
            }}
        }
        .alert("저장했습니다",isPresented:Binding(get:{ finished != nil },set:{ if !$0 { finished = nil } }),presenting:finished) { path in
            Button("열기") { NSWorkspace.shared.open(URL(fileURLWithPath:path)) }
            Button("Finder에서 보기") { NSWorkspace.shared.activateFileViewerSelecting([URL(fileURLWithPath:path)]) }
            Button("닫기",role:.cancel) {}
        } message: { path in Text(URL(fileURLWithPath:path).lastPathComponent + "  ·  " + details(path)) }
        // Files opened from Finder ("Open With" or dropped on the app icon).
        .onOpenURL { url in if url.isFileURL { add([url]) } }
        .handlesExternalEvents(preferring:["*"],allowing:["*"])
        .sheet(isPresented:$drawingSignature) { SignaturePad { data in stamp = data; preview = nil } }
        .alert("문서를 처리하지 못했습니다.",isPresented:Binding(get:{ failure != nil },set:{ if !$0 { failure = nil } })) {
            Button("확인") {}
        } message:{ Text(failure ?? "") }
    }
}
@main struct PDFUtil: App {
    var body: some Scene {
        WindowGroup("PDF Util") { Workspace() }.defaultSize(width:1080,height:760)
    }
}
