package com.appzzang.pdf_util_android;

/** The same catalogue, order and wording as the Mac app. */
enum Tools {
    MERGE(Group.ORGANIZE,"PDF 합치기","pdf",R.drawable.ic_tool_merge,"여러 PDF를 원하는 순서로 하나로 합칩니다."),
    SPLIT(Group.ORGANIZE,"PDF 분할","split",R.drawable.ic_tool_split,"원하는 쪽수 또는 범위로 나눠 ZIP으로 저장합니다."),
    EDIT(Group.ORGANIZE,"페이지 구성","pdf",R.drawable.ic_tool_pages,"페이지를 골라 빼고, 순서를 바꾸고, 복제합니다."),
    ROTATE(Group.ORGANIZE,"PDF 회전","pdf",R.drawable.ic_tool_rotate,"선택한 페이지를 90도 단위로 돌립니다."),
    BATCH(Group.ORGANIZE,"일괄 처리","batch",R.drawable.ic_tool_batch,"각 파일에 같은 범위와 회전을 적용합니다."),
    COMPRESS(Group.OPTIMIZE,"PDF 압축","compress",R.drawable.ic_tool_compress,"큰 이미지를 다시 저장해 용량을 줄입니다."),
    PNG(Group.CONVERT,"PDF → PNG","png",R.drawable.ic_tool_image,"페이지별 이미지를 ZIP으로 저장합니다."),
    JPG(Group.CONVERT,"PDF → JPG","jpg",R.drawable.ic_tool_jpg,"페이지별 JPG 사진을 ZIP으로 저장합니다."),
    PHOTO(Group.CONVERT,"사진 → PDF","pdf",R.drawable.ic_tool_photo,"JPG·PNG 사진을 PDF로 만듭니다."),
    SCAN(Group.CONVERT,"PDF로 스캔","pdf",R.drawable.ic_tool_scan,"문서를 촬영해 PDF로 저장합니다."),
    OCR(Group.CONVERT,"OCR PDF","ocr",R.drawable.ic_tool_ocr,"한글·영문을 인식해 검색 가능한 PDF로 만듭니다."),
    SIGN(Group.EDIT,"PDF에 서명","sign",R.drawable.ic_tool_sign,"직접 그린 서명이나 도장 이미지를 넣습니다."),
    WATERMARK(Group.EDIT,"워터마크","watermark",R.drawable.ic_tool_stamp,"글자나 이미지를 옅게 덮습니다."),
    NUMBER(Group.EDIT,"페이지 번호","number",R.drawable.ic_tool_number,"모든 쪽에 번호를 차례로 넣습니다."),
    CROP(Group.EDIT,"PDF 자르기","crop",R.drawable.ic_tool_crop,"드래그한 영역만 보이게 여백을 잘라냅니다."),
    TEXT(Group.EDIT,"텍스트 추가","text",R.drawable.ic_tool_text,"선택 영역에 한 줄을 추가합니다."),
    REPLACE(Group.EDIT,"본문 바꾸기","replace",R.drawable.ic_tool_replace,"한 덩어리로 저장된 문구를 찾아 바꿉니다."),
    CORRECT(Group.EDIT,"영역 글자 교체","correct",R.drawable.ic_tool_correct,"영역을 흰색으로 지우고 글자를 넣습니다. 쪽이 이미지로 바뀝니다."),
    FORM(Group.EDIT,"입력 양식","form",R.drawable.ic_tool_form,"선택한 위치에 한 줄 입력란을 만듭니다."),
    HIGHLIGHT(Group.EDIT,"형광펜","highlight",R.drawable.ic_tool_highlight,"원하는 부분을 노란색으로 강조합니다."),
    NOTE(Group.EDIT,"메모 추가","note",R.drawable.ic_tool_note,"PDF 주석으로 메모를 남깁니다."),
    CLEAR(Group.EDIT,"주석 제거","clearNotes",R.drawable.ic_tool_erase,"메모와 형광펜을 지웁니다."),
    PROTECT(Group.SECURE,"PDF 보호","protect",R.drawable.ic_tool_lock,"열 때 필요한 암호를 겁니다."),
    UNLOCK(Group.SECURE,"PDF 잠금해제","pdf",R.drawable.ic_tool_unlock,"알고 있는 암호를 입력해 암호 없는 파일로 저장합니다."),
    REDACT(Group.SECURE,"개인정보 삭제","redact",R.drawable.ic_tool_redact,"영역을 검게 지웁니다. 쪽이 이미지로 바뀝니다."),
    COMPARE(Group.SECURE,"문서 비교","compare",R.drawable.ic_tool_compare,"두 파일의 달라진 부분을 빨갛게 표시합니다.");

    enum Group {
        ORGANIZE("정리",0xffee6c4d), OPTIMIZE("최적화",0xff6fa544), CONVERT("변환·인식",0xffc59a0b),
        EDIT("편집·서명",0xffa8678f), SECURE("보안·검토",0xff4a78a8);
        final String title; final int color;
        Group(String title,int color){this.title=title;this.color=color;}
    }

    final Group group;
    final String title,mode,hint;
    final int icon;
    Tools(Group group,String title,String mode,int icon,String hint){
        this.group=group;this.title=title;this.mode=mode;this.icon=icon;this.hint=hint;
    }
    public String toString(){return title;}
    boolean region(){return this==CROP||this==TEXT||this==CORRECT||this==HIGHLIGHT||this==NOTE||this==REDACT||this==FORM||this==SIGN;}
    boolean input(){return this==NUMBER||this==TEXT||this==CORRECT||this==NOTE||this==FORM||this==REPLACE||this==PROTECT||this==SIGN||this==WATERMARK;}
    boolean photos(){return this==PHOTO||this==SCAN;}
    boolean zip(){return this==JPG||this==BATCH||this==PNG||this==SPLIT;}
}
