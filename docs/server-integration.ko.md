# 앱 ↔ 서버 연동 안내

앱의 방·가구·프로젝트·배치안·배치 좌표·방 환경(문/창문/콘센트)은 모두 `server/` 백엔드에 저장된다.
Firebase와 앱 내 임시 저장소(RoomCatalog, FurnitureCatalog, PlacementStore 사용처, RoomEnvironmentStore)는 제거했다.

## 실행

```sh
cd server && bun install && bun run dev   # http://localhost:3000
```

- 에뮬레이터: 기본 주소 `http://10.0.2.2:3000/api/v1/` 그대로 사용
- 실기기: `local.properties`에 PC의 LAN IP 지정 후 다시 빌드
  ```properties
  api.baseUrl=http://192.168.0.10:3000/api/v1/
  ```
- http 평문 통신은 debug 빌드에서만 허용된다 (`usesCleartextTraffic`).

앱을 처음 켜면 로그인/회원가입 화면이 나온다. 토큰은 SharedPreferences에 저장되어 자동 로그인되고,
서버가 401을 주면 로그인 화면으로 돌아간다. 마이페이지 탭에서 로그아웃할 수 있다.

## 구조

| 위치 | 역할 |
|---|---|
| `data/ApiModels.kt` | 서버 JSON과 1:1 모델 (길이는 정수 mm) |
| `data/ApiService.kt` | Retrofit 인터페이스 (친구·초대 API 포함, UI는 미구현) |
| `data/Backend.kt` | OkHttp/Retrofit 설정, 토큰 저장(SessionStore), `Backend.call { }` 오류 변환 |
| `data/ApiUi.kt` | `launchApi { }`, 한국어 오류 문구, 미터↔mm 변환 |
| `feature/placement/ServerMapping.kt` | 서버 모델 ↔ 배치 엔진(격자/RoomFixture) 변환 |

## 화면별 동작

- **방/가구**: 화면 입력은 미터, 서버에는 mm로 저장. 가구는 서버 필수값인 높이를 입력해야 하고, 종류는 비우면 "기타".
  방 편집의 문/창문 개수 입력은 제거했다. 문·창문·콘센트는 배치 화면의 '방 환경 설정'에서 추가한다.
- **프로젝트**: 만들 때 기준 방이 필요하다 (서버가 방을 프로젝트 전용으로 복사). 공유 여부는 멤버 수로 자동 판단.
  소유자는 이름 수정/삭제, 초대받은 멤버는 '프로젝트 나가기'만 가능.
- **배치안**: 생성·복제·삭제. 복제본 이름은 기존 규칙대로 "(복사 N)".
- **배치안의 가구**: 가구를 추가하면 서버에 placement가 생기고, 기존 가구와 겹치지 않는 빈자리에 놓인다.
  배치 시점의 치수가 복사되므로 원본 가구를 지워도 배치는 남는다.
- **배치 화면**: 드래그·회전·방 환경 편집은 로컬에서 즉시 반영되고, 조작이 0.6초 멈추거나 화면을 떠날 때
  바뀐 항목만 서버에 저장한다. 문·창문 편집은 프로젝트의 방 복사본(`/rooms/{id}/openings`)에 저장된다.
  - 벽: n/e/s/w = 위/오른쪽/아래/왼쪽, 경첩 `left`/`right` = 벽 시작점/끝점 쪽, 창틀·콘센트 높이 = `sillHeight`.

## 테스트

```sh
./gradlew :app:testDebugUnitTest                      # 변환 로직 단위 테스트 포함
API_CONTRACT_URL=http://localhost:3000/api/v1/ ./gradlew :app:testDebugUnitTest --tests '*ApiContractTest*'
```

`ApiContractTest`는 실제 서버에 회원가입부터 배치·문 편집·삭제까지 전체 흐름을 요청해 형식이 맞는지 확인한다.
`API_CONTRACT_URL`이 없으면 건너뛴다.

## 남은 작업

- 친구 추가·프로젝트 초대 UI (API 클라이언트는 준비됨, 공유 버튼은 현재 "준비 중" 안내)
- 공동 편집 시 `GET /projects/{id}/revision` 폴링으로 다른 사람의 변경 반영
- 라이브러리 방(방 탭)의 문·창문 편집 화면 — 현재는 프로젝트 안에서만 편집
