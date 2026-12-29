#!/usr/bin/env python3
"""방치킥 배포 전 회귀 검사 — 2026-12-29에 실제로 깨졌던 항목만 검사한다.
사용법: python3 qa/regression-guard/check.py [index.html 경로]
기본 경로: 저장소 루트의 docs/index.html
하나라도 FAIL이면 종료 코드 1. 배포 전에 반드시 통과해야 한다.
검사 기준 삭제·완화·우회·임의 변경 금지 (qa/regression-guard/README.md 참조)."""
import re, sys, pathlib
if len(sys.argv) > 1:
    p = pathlib.Path(sys.argv[1])
else:
    p = pathlib.Path(__file__).resolve().parents[2] / "docs" / "index.html"
s = p.read_text(encoding="utf-8")
checks = [
 ("상단 앱 설치 버튼 존재·항상 표시", 'id="installBtn"' in s and "앱 설치" in s and not re.search(r'installBtn[^>]*display:\s*none', s)),
 ("PNG 아이콘 192/512 참조", "icon-192.png" in (p.parent/"manifest.webmanifest").read_text() and "icon-512.png" in (p.parent/"manifest.webmanifest").read_text()),
 ("photoName 함수 정의 (공유 중단 회귀)", bool(re.search(r"function photoName\b", s))),
 ("카톡 문구 두 줄·제목 없음", 'return "위치: "+place()+"\\n업체: "' in s and "김포시 신고방\\n" not in s),
 ("카톡 버튼이 사진 공유창 호출", "await sharePhotos(kakaoText()" in s and "navigator.share" in s and "files" in s),
 ("공유 실패 시 오류 표시 (조용한 폴백 금지)", "공유 실패: " in s),
 ("사진 없으면 안내", "사진이 없습니다" in s),
 ("재시작·촬영 탭 진입 시 사진 삭제", "startCam();clearPhotos();" in s and 'if(t==="촬영")clearPhotos()' in s),
 ("저장 사진 자동 복원 호출 없음", s.count("loadSavedPhotos") == 1),  # 정의만, 호출 없음
 ("지번 주소 사용", "address?.address_name" in s or ".address.address_name" in s),
 ("업체별 메일 분리", "async function mailShare()" in s and "groups()" in s),
 ("버전 표시 존재", bool(re.search(r"웹 v\d+", s))),
]
bad = 0
for name, ok in checks:
    print(("PASS" if ok else "FAIL"), name)
    bad += 0 if ok else 1
print(f"결과: {len(checks)-bad}/{len(checks)} PASS")
sys.exit(1 if bad else 0)
