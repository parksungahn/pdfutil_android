# LightPDF · ezPDF · 알PDF · iLovePDF 기능 분석과 구현 가능성

[추가 분석 — iLovePDF와 PDF Util 0.2.1의 기능 및 UX 비교](docs/ilovepdf.md)

아래는 초기 기술 검토 기록이다. 현재 앱의 구현 상태와 사용법은 [README](README.md)를 기준으로 한다.

조사일: 2026-12-30. 대상: Windows, macOS, Android, iOS (Flutter 기준).
"라이트pdf"는 LightPDF(lightpdf.com)로 해석했습니다.

## 결론

**전부는 불가능합니다.** 보기, 페이지 편집, 주석, 암호, HWP 보기와 변환 쪽은 무료 라이브러리로 만들 수 있습니다. 본문 직접 편집, Office 변환, AI 기능은 같은 품질로 만들기 어렵거나 운영비가 듭니다.

표시: ✅ 가능 · 🟡 제한적이거나 직접 구현 필요 · ❌ 현실적으로 어려움
"제품" 열은 공식 페이지에서 확인한 제품입니다. 빈칸이나 누락은 "없다"가 아니라 "확인하지 못함"입니다. L=LightPDF, E=ezPDF, A=알PDF.

## 기능별 판정

| 기능 | 제품 | 판정 | 방법 / 한계 |
|---|---|---|---|
| PDF 보기, 검색, 텍스트 복사 | E A | ✅ | pdfrx (MIT) + PDFium |
| 병합, 분할, 추출, 삭제, 회전, 순서 변경 | L E A | ✅ | pdfrx_engine 또는 qpdf (Apache-2.0) |
| 자르기, 페이지 크기 조정, 페이지 번호, 머리말·꼬리말 | L A | ✅ | PDFium 편집 API로 직접 구현 |
| 주석, 하이라이트, 메모, 도형, 스탬프, 링크 | L E A | 🟡 | PDFium 주석 API. pdfrx 밖에서 FFI 작업 필요 |
| 워터마크, 도장·서명 이미지 삽입 | L E A | ✅ | 이미지·텍스트 객체 추가 |
| 양식 작성 | L A | 🟡 | PDFium 양식 API 연동 필요 |
| 양식 만들기 | L | 🟡 | 직접 구현, 작업량 큼 |
| 열기 암호, 권한 암호, 암호 해제(암호를 알 때) | L E A | ✅ | qpdf |
| 인증서 전자서명 | E A | 🟡 | PoDoFo (MPL-2.0 선택). 모바일 빌드는 공식 지원이 아니어서 검증 필요 |
| 압축·최적화 | L E A | 🟡 | qpdf 무손실 + 이미지 재압축 직접 구현 |
| 이미지 → PDF, PDF → 이미지 | L E A | ✅ | pdfrx_engine, PDFium 렌더링 |
| PDF → TXT | L A | ✅ | PDFium 텍스트 추출 |
| HWP/HWPX 보기, → PDF | E A | 🟡 | rhwp (MIT, Rust). Flutter 패키지가 없어 FFI 연동 필요. 변환 충실도는 실제 문서로 시험 필요 |
| Word·Excel·PPT → PDF | L E A | ❌ | 모바일에 넣을 만한 무료 라이브러리를 찾지 못함. 데스크톱은 사용자가 설치한 LibreOffice/MS Office 호출 가능 |
| PDF → Word·Excel·PPT·HWP | L E A | ❌ | pdf2docx는 MIT지만 AGPL인 PyMuPDF에 의존하고 관리가 중단됨. 직접 만들면 표와 레이아웃 품질이 낮음 |
| OCR | L A | 🟡 | Android: ML Kit(Google 약관) / iOS·macOS: Apple Vision / Windows: 내장 OCR. 대안은 Tesseract(Apache-2.0, 한국어 데이터 있음) |
| 기존 본문 텍스트·이미지 편집 | L E A | 🟡 | 텍스트 객체 단위 수정 정도. 문단 재배치와 폰트 일치는 매우 어려움 |
| 개인정보 마스킹(완전 삭제) | L E | 🟡 | 직접 구현. 안전한 대안은 해당 페이지를 이미지로 바꾼 뒤 가리기(텍스트 선택은 사라짐) |
| 문서 비교 | L E | 🟡 | 텍스트 비교 + 화면 비교 직접 구현 |
| 스캔(카메라 → PDF) | L A | ✅ | 모바일 OS 문서 스캔 기능 연동 |
| TTS 읽어주기 | E | ✅ | OS 음성 합성 |
| 클라우드 연동 | A | 🟡 | 각 서비스 API 등록 필요. 시스템 파일 선택기를 쓰면 간단 |
| AI 요약·채팅·번역 | L A | ❌ (무료 조건) | 외부 AI API 비용 발생. 사용자가 자기 키를 넣는 방식은 가능 |
| DRM 문서 배포 | E | ❌ | 전용 리더와 키 관리가 필요한 별도 제품 |
| 가상 프린터 | (세 곳 모두 확인 못 함) | ❌ | Windows는 서명된 드라이버 필요. OS의 "PDF로 저장"으로 대체 |

## 라이선스

**사용 가능 (비공개 소스 배포도 가능, 고지 의무는 있음)**
- pdfrx, pdfrx_engine, rhwp: MIT
- qpdf, Tesseract, hwplib(Java라 Flutter에는 부적합): Apache-2.0
- PDFium: BSD 계열. 배포 전에 저장소의 LICENSE 원문 확인 필요
- PoDoFo: LGPL-2.0+ 또는 MPL-2.0 중 선택. iOS 배포에는 MPL 선택을 권장

**피해야 함**
- MuPDF, PyMuPDF, iText, Ghostscript: AGPL(또는 상용 라이선스)
- H2Orestart: GPL-3.0

ML Kit, Apple Vision, Windows OCR은 오픈소스가 아니라 OS·업체 제공 기능입니다. ML Kit은 사용 지표를 Google에 보내므로 사용자에게 알려야 합니다.

## 권장 범위

1. **1차:** 보기, 병합·분할·페이지 정리, 이미지 ↔ PDF, 암호, 워터마크, 도장, 압축(무손실)
2. **2차:** 주석, 양식 작성, OCR, 스캔, HWP 보기·변환
3. **3차 (시험 후 결정):** 인증서 서명, 마스킹, 문서 비교, 제한적 텍스트 편집
4. **제외:** Office 양방향 변환, AI, DRM, 가상 프린터

## 확인하지 못한 것

- 알PDF Android판 기능, ezPDF Editor Uno 상세 기능
- 라이브러리의 4개 플랫폼 실제 빌드 (문서 조사만 했고 코드는 돌려 보지 않음)
- Apple Vision과 Windows OCR의 한국어 지원, PDFium의 주석·양식·편집 범위는 공식 문서를 끝까지 대조하지 않은 일반 지식 기준
- 라이선스 정리는 법률 자문이 아님

## 출처

- [LightPDF 도구 목록](https://lightpdf.com/tools), [LightPDF 편집기](https://lightpdf.com/pdf-editor)
- [ezPDF](https://www.ezpdf.co.kr/), [유니닥스 솔루션](https://www.unidocs.co.kr/solution)
- [알PDF 제품](https://www.altools.co.kr/product/ALPDF), [알PDF App Store](https://apps.apple.com/kr/app/id6738806904)
- [pdfrx](https://github.com/espresso3389/pdfrx), [pdfium-binaries](https://github.com/bblanchon/pdfium-binaries), [qpdf](https://github.com/qpdf/qpdf), [PoDoFo](https://github.com/podofo/podofo)
- [rhwp](https://github.com/edwardkim/rhwp), [Tesseract](https://github.com/tesseract-ocr/tesseract), [ML Kit 약관](https://developers.google.com/ml-kit/terms)
- [pdf2docx](https://github.com/dothinking/pdf2docx), [PyMuPDF](https://github.com/pymupdf/PyMuPDF), [MuPDF](https://github.com/ArtifexSoftware/mupdf), [iText](https://github.com/itext/itext-java), [Ghostscript](https://github.com/ArtifexSoftware/ghostpdl), [H2Orestart](https://github.com/ebandal/H2Orestart)
