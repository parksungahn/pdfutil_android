package com.appzzang.pdf_util_android;

enum Tools {
    MERGE("PDF 합치기","pdf","목록 순서대로 PDF 한 개로 저장합니다."),
    EDIT("페이지 추출·정리","pdf","원하는 페이지 번호만 입력하세요."),
    SPLIT("페이지별 분할","split","한 쪽씩 분리한 PDF를 ZIP으로 저장합니다."),
    PNG("PDF → PNG","png","페이지별 이미지를 ZIP으로 저장합니다."),
    PHOTO("사진 → PDF","pdf","사진을 추가하거나 문서를 촬영하세요."),
    OCR("한글·영문 OCR","ocr","글자를 인식해 검색 가능한 PDF로 만듭니다."),
    REPLACE("본문 찾아 바꾸기","replace","한 덩어리로 저장된 문구를 원본 글꼴로 바꿉니다. 원본 글꼴과 글자 폭에 따라 결과를 확인하세요."),
    CLEAR("주석 제거","clearNotes","선택한 쪽에서 메모와 형광펜을 제거합니다."),
    TEXT("텍스트 추가","text","선택 영역에 한 줄을 추가합니다."),
    CORRECT("영역 글자 교체","correct","선택 영역을 흰색으로 지운 후 글자를 넣습니다. 모든 쪽을 이미지로 변환합니다."),
    HIGHLIGHT("형광펜","highlight","원하는 부분을 노란색으로 강조합니다."),
    NOTE("메모 추가","note","PDF 주석으로 메모를 남깁니다."),
    REDACT("개인정보 삭제","redact","선택 영역을 검게 지우고 모든 쪽을 이미지로 변환합니다. 저장 후 반드시 확인하세요."),
    FORM("입력 양식 만들기","form","선택한 위치에 한 줄 입력란을 추가합니다."),
    COMPARE("문서 비교","compare","원본과 수정본을 차례로 추가하세요. 달라진 픽셀은 빨간색으로 표시됩니다."),
    BATCH("파일별 일괄 처리","batch","각 파일에 같은 페이지 범위와 회전을 적용해 ZIP으로 저장합니다.");
    final String title,mode,hint;
    Tools(String title,String mode,String hint){this.title=title;this.mode=mode;this.hint=hint;}
    public String toString(){return title;}
    boolean region(){return this==TEXT||this==CORRECT||this==HIGHLIGHT||this==NOTE||this==REDACT||this==FORM;}
    boolean input(){return this==TEXT||this==CORRECT||this==NOTE||this==FORM||this==REPLACE;}
    boolean zip(){return this==BATCH||this==PNG||this==SPLIT;}
}
