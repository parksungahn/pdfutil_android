import SwiftUI
import PDFKit
import UniformTypeIdentifiers

enum Tool: String, CaseIterable {
    case merge = "PDF 합치기", edit = "페이지 추출·정리", split = "페이지별 분할", batch = "일괄 처리"
    case images = "PDF → PNG", photo = "사진 → PDF", ocr = "한글·영문 OCR"
    case text = "텍스트 추가", replace = "본문 찾아 바꾸기", correct = "영역 글자 교체", form = "입력 양식 만들기"
    case note = "메모 추가", highlight = "형광펜", clearNotes = "주석 제거", redact = "개인정보 삭제", compare = "문서 비교"
    var section: String? {
        switch self {
        case .merge: return "문서 정리"
        case .images: return "변환과 인식"
        case .text: return "편집"
        case .note: return "검토와 보안"
        default: return nil
        }
    }
    var icon: String {
        switch self {
        case .merge: return "square.stack"
        case .edit: return "rectangle.on.rectangle.angled"
        case .split: return "scissors"
        case .images: return "photo.on.rectangle"
        case .photo: return "doc.badge.plus"
        case .batch: return "square.stack.3d.up"
        case .ocr: return "text.viewfinder"
        case .replace: return "text.magnifyingglass"
        case .clearNotes: return "eraser"
        case .text: return "textformat"
        case .correct: return "pencil.line"
        case .note: return "note.text"
        case .highlight: return "highlighter"
        case .redact: return "eye.slash"
        case .form: return "rectangle.and.pencil.and.ellipsis"
        case .compare: return "rectangle.split.2x1"
        }
    }
    var mode: String {
        switch self {
        case .merge,.edit,.photo: return "pdf"
        case .images: return "png"
        default: return String(describing:self)
        }
    }
    var region: Bool { [.text,.correct,.note,.form,.highlight,.redact].contains(self) }
    var input: Bool { [.text,.correct,.note,.form].contains(self) }
    var zip: Bool { [.split,.images,.batch].contains(self) }
    var hint: String {
        switch self {
        case .merge: return "목록 순서대로 하나의 PDF로 저장합니다."
        case .edit: return "필요한 페이지만 고르고 순서와 방향을 바꿉니다."
        case .split: return "각 페이지를 PDF로 분리해 ZIP으로 저장합니다."
        case .images: return "각 페이지를 PNG로 변환해 ZIP으로 저장합니다."
        case .photo: return "JPG와 PNG 사진을 한 장씩 PDF에 담습니다."
        case .ocr: return "이 Mac에서 한글과 영어를 인식해 검색 가능한 PDF를 만듭니다."
        case .batch: return "각 파일에 같은 범위와 회전을 적용하고 ZIP으로 묶습니다."
        case .replace: return "한 덩어리로 저장된 문구를 원본 글꼴로 바꿉니다. 줄바꿈과 글자 폭을 확인하세요."
        case .clearNotes: return "선택한 쪽에서 메모와 형광펜을 제거합니다."
        case .text: return "지정한 영역에 한 줄의 텍스트를 추가합니다."
        case .correct: return "선택 부분을 흰색으로 지우고 글자를 넣습니다. 모든 쪽이 이미지로 바뀝니다."
        case .note: return "지정한 위치에 PDF 메모를 남깁니다."
        case .highlight: return "드래그한 영역을 노란색으로 강조합니다."
        case .redact: return "영역을 검게 지우고 모든 쪽을 이미지로 변환합니다. 저장 전 결과를 확인하세요."
        case .form: return "지정한 위치에 입력 가능한 한 줄 양식 필드를 만듭니다."
        case .compare: return "두 파일의 같은 쪽을 비교해 달라진 픽셀을 빨간색으로 표시합니다."
        }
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
struct Source: Identifiable {
    let id = UUID()
    let url: URL
    let count: Int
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
func execute(_ mode: String, _ paths: [URL], _ range: String = "", _ angle: Int = 0, _ region:String = "", _ text:String = "") throws -> Data {
    let dir = Bundle.main.resourceURL!
    let run = Process(), pipe = Pipe()
    run.executableURL = dir.appendingPathComponent("jre/bin/java")
    let input = Pipe()
    run.standardInput = input
    let helper = Bundle.main.executableURL!.deletingLastPathComponent().appendingPathComponent("Recognize")
    run.arguments = ["-Djava.awt.headless=true","-Dpdfutil.ocr="+helper.path,"-cp",dir.path+"/engine/*","pdfutil.Cli",mode,range,String(angle)] + paths.map(\.path)
    run.standardOutput = pipe
    try run.run()
    if !["pdf","split","png","count","preview"].contains(mode) {
        try input.fileHandleForWriting.write(contentsOf:Data((region+"\n"+text+"\n").utf8))
    }
    try input.fileHandleForWriting.close()
    let result = pipe.fileHandleForReading.readDataToEndOfFile()
    run.waitUntilExit()
    guard run.terminationStatus == 0, !result.isEmpty else { throw CocoaError(.fileReadCorruptFile) }
    return result
}
struct Workspace: View {
    @State private var tool = Tool.merge
    @State private var items = [Source]()
    @State private var range = ""
    @State private var angle = 0
    @State private var preview: PDFDocument?
    @State private var busy = false
    @State private var message = "모든 문서를 이 Mac에서 처리합니다."
    @State private var failure = false
    @State private var dropping = false
    @State private var box = ""
    @State private var find = ""
    @State private var content = ""
    @State private var areaImage: NSImage?
    @State private var choosingArea = false
    private var count: Int { items.reduce(0) { $0+$1.count } }

    func add(_ urls: [URL]) {
        guard !urls.isEmpty, !busy else { return }
        busy = true
        Task {
            do {
                let incoming = try await Task.detached {
                    try urls.map { url in
                        let data = try execute("count",[url])
                        guard let n = Int(String(decoding:data,as:UTF8.self)) else { throw CocoaError(.fileReadCorruptFile) }
                        return Source(url:url,count:n)
                    }
                }.value
                box = ""; items += incoming
                busy = false
                generate(original:true)
            } catch { busy = false; failure = true }
        }
    }
    func choose() {
        let p = NSOpenPanel()
        p.allowsMultipleSelection = true
        p.allowedContentTypes = tool == .photo ? [.jpeg,.png] : [.pdf,.png,.jpeg]
        if p.runModal() == .OK { add(p.urls) }
    }
    func selectArea() {
        guard !busy,!items.isEmpty else {return}
        let paths = items.map(\.url), spec = range, degrees = angle
        busy = true
        Task {
            defer {busy = false}
            do {
                let data = try await Task.detached {try execute("preview",paths,spec,degrees)}.value
                areaImage = NSImage(data:data)
                choosingArea = areaImage != nil
            } catch {failure = true}
        }
    }
    func generate(save: Bool = false,original:Bool = false) {
        guard !items.isEmpty, !busy else { return }
        if !original && tool.region && box.isEmpty {selectArea();return}
        if !original && tool == .compare && items.count != 2 { message="비교할 원본과 수정본 두 개를 추가하세요."; return }
        let paths = items.map(\.url), degrees = angle, region = tool == .replace ? find : box, text = content
        if !original && (content.count>512 || find.count>512) {message="한 번에 512자까지 입력하세요.";return}
        let spec = tool == .batch && !save ? "" : range
        let mode = original || (!save && tool.zip) ? "pdf" : tool.mode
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
        busy = true
        Task {
            defer { busy = false }
            do {
                let data = try await Task.detached { try execute(mode,paths,spec,degrees,region,text) }.value
                if let dest = destination {
                    try data.write(to:dest,options:.withoutOverwriting)
                    message = "저장 완료   " + dest.lastPathComponent
                    if !tool.zip { preview = PDFDocument(data:data) }
                } else {
                    preview = PDFDocument(data:data)
                    message = (original ? "원본 미리보기" : "결과 미리보기")+"   \(preview?.pageCount ?? 0)쪽"
                }
            } catch { failure = true }
        }
    }
    func rearrange(_ i: Int, _ delta: Int) {
        if delta == 0 { items.remove(at:i) } else { items.swapAt(i,i+delta) }
        box = ""; range = ""
        message = "파일 순서에 맞춰 페이지 번호를 갱신했습니다."
        generate(original:true)
    }
    var sidebar: some View {
        VStack(alignment:.leading,spacing:8) {
            Label("PDF Util",systemImage:"doc.fill").font(.title2.bold()).foregroundStyle(.blue).padding(.bottom,6)
            ScrollView { VStack(alignment:.leading,spacing:1) {
            ForEach(Tool.allCases,id:\.self) { t in
                if let section=t.section {
                    Text(section).font(.caption.bold()).foregroundStyle(.secondary).padding(.top,9).padding(.leading,6)
                }
                Button {
                    tool = t; box = ""; find = ""; content = ""; preview = nil
                    if !items.isEmpty {generate(original:true)}
                } label: {
                    Label(t.rawValue,systemImage:t.icon).frame(maxWidth:.infinity,alignment:.leading)
                        .padding(.horizontal,8).padding(.vertical,5).background(tool == t ? Color.blue.opacity(0.13) : .clear,in:RoundedRectangle(cornerRadius:8))
                        .foregroundStyle(tool == t ? Color.blue : Color.primary)
                }.buttonStyle(.plain)
            }
            }}
            Spacer()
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
    var body: some View {
        HStack(spacing:0) {
            sidebar
            Divider()
            VStack(alignment:.leading,spacing:17) {
                Text(tool.rawValue).font(.system(size:25,weight:.bold))
                Text(tool.hint).foregroundStyle(.secondary)
                fileList.frame(minHeight:110)
                if tool == .replace {
                    TextField("찾을 문구",text:$find).textFieldStyle(.roundedBorder)
                    TextField("바꿀 문구",text:$content).textFieldStyle(.roundedBorder)
                }
                if tool.region {
                    Divider()
                    Button(box.isEmpty ? "첫 장에서 영역 지정…" : "영역 다시 지정…"){selectArea()}.disabled(items.isEmpty)
                    Text("선택한 모든 쪽에 같은 영역을 적용합니다.").font(.caption).foregroundStyle(.secondary)
                    if tool.input {
                        TextField(tool == .form ? "초기값 (선택 사항)" : "입력할 내용",text:$content).textFieldStyle(.roundedBorder)
                            .onChange(of:content){_ in preview = nil}
                    }
                }
                Divider()
                HStack {
                    Text("페이지").bold()
                    TextField("전체 페이지",text:$range).textFieldStyle(.roundedBorder).onSubmit { generate() }
                        .onChange(of:range) { _ in preview = nil; box = "" }
                    Button { angle = (angle+90)%360; box = ""; generate(original:true) } label:{Label("\(angle)°",systemImage:"rotate.right")}
                }
                Text("예시  3, 1-2, 3   ·   순서 지정과 복제 가능").font(.caption).foregroundStyle(.secondary)
                HStack {
                    Button("초기화"){ items = []; box = ""; find = ""; content = ""; range = ""; angle = 0; preview = nil; message = "파일을 추가하세요." }
                    Spacer()
                    Button(!tool.zip ? "PDF 저장…" : "ZIP 저장…"){ generate(save:true) }
                        .keyboardShortcut("s").buttonStyle(.borderedProminent).controlSize(.large)
                }.disabled(items.isEmpty)
            }.padding(24).frame(minWidth:380,idealWidth:410,maxWidth:500)
            Divider()
            VStack {
                HStack {
                    Text("미리보기").font(.headline)
                    Spacer()
                    Button { generate() } label:{ Label("새로고침",systemImage:"arrow.clockwise") }.disabled(items.isEmpty)
                }
                if let preview { Viewer(document:preview) }
                else {
                    Spacer()
                    Image(systemName:"doc.richtext").font(.system(size:45)).foregroundStyle(.tertiary)
                    Text(items.isEmpty ? "파일을 추가하면 여기에 표시됩니다." : "새로고침으로 결과를 확인하세요.").foregroundStyle(.secondary)
                    Spacer()
                }
                HStack {
                    if busy { ProgressView().controlSize(.small) }
                    Text(busy ? "문서 처리 중…" : message).font(.callout).foregroundStyle(.secondary).lineLimit(2)
                }
            }.padding(18).frame(minWidth:310,maxWidth:.infinity).background(Color.secondary.opacity(0.07))
        }.disabled(busy).frame(minHeight:600)
        .sheet(isPresented:$choosingArea) {
            if let image=areaImage { AreaPicker(image:image){ value in
                box=value;preview=nil
                if !tool.input || !content.isEmpty || tool == .form {generate()}
            }}
        }
        .alert("문서를 처리하지 못했습니다.",isPresented:$failure) {
            Button("확인") {}
        } message:{ Text("파일, 저장 권한, 페이지 범위와 입력 내용을 확인하세요. 본문 교체는 문구가 나뉘거나 글꼴에 없는 문자일 때 제한됩니다. 암호나 전자서명이 있는 PDF는 지원하지 않습니다.") }
    }
}
@main struct PDFUtil: App {
    var body: some Scene {
        WindowGroup("PDF Util") { Workspace() }.defaultSize(width:1080,height:760)
    }
}
