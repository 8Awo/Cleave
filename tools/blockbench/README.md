# HeavyMetal Animation Exporter

HeavyMetal의 대검, 카메라, 양팔 1인칭 애니메이션을 Blockbench에서 JSON으로 내보내는 로컬 플러그인입니다. 버전 1.6.2에서는 이미 전역 회전이 활성화된 팔의 로컬 회전값도 변환할 수 있습니다. 이벤트 마커에는 `hm:` 접두사가 필요하지 않습니다.

## 설치 및 사용

1. Blockbench Desktop 5.2.3 이상에서 **File → Plugins**를 엽니다.
2. **Cameras** 플러그인을 설치하고 활성화합니다.
3. Plugins 창의 **Load Plugin from File** 버튼(파일 아이콘)을 눌러 같은 폴더의 **heavy_metal_exporter.js**를 선택합니다. 파일 이름은 그대로 유지하세요.
4. 대검 `.bbmodel` 프로젝트를 열고 **Animate** 모드로 전환합니다.
5. **File → Export → Export HeavyMetal Animations...**를 선택합니다.
6. 애니메이션을 선택합니다. 현재 선택한 애니메이션이 기본값입니다. **All animations (ZIP)**를 선택하면 모든 클립을 개별 JSON으로 묶어 저장합니다.
7. `idle.json`, `attack_01.json`, `attack_02.json` 등 런타임에서 사용하는 클립을 다음 폴더에 배치합니다. ZIP을 선택했다면 압축을 풀고 해당 JSON 파일들을 복사합니다.

이전 버전을 같은 파일에서 불러왔다면 Plugins 창에서 플러그인을 Reload하면 됩니다. 다른 위치의 복사본을 사용 중이라면 이 폴더의 최신 파일을 선택하세요.

```text
src/main/resources/assets/heavy_metal/animations/greatsword/
```

게임을 실행 중이라면 리소스 리로드(F3 + T)를 통해 변경된 무기 애니메이션을 읽을 수 있습니다. 기존 리소스 파일은 플러그인이 자동으로 덮어쓰지 않습니다.

## 팔 회전 전역 좌표계 변환

무기를 부모 그룹으로 둔 `right_arm`, `left_arm`의 기존 로컬 회전 애니메이션을 전역 회전으로 변환할 때 사용합니다. 팔 피벗의 위치는 계속 무기를 따라가며 팔 방향은 전역 좌표로 독립적으로 조절할 수 있습니다.

1. 변환할 애니메이션에서 기존 로컬 회전값을 가진 팔을 확인합니다. **Rotate in Global Space(전역 공간에서 회전)**가 이미 켜져 있어도 변환할 수 있습니다.
2. Animate 모드의 **Animation → Convert Local Arm Rotations to Global...**을 선택합니다.
3. **Current frame only**, **Selected animation**, **All animations** 중 하나를 선택합니다. 전역 회전이 이미 켜져 있지만 키 값이 여전히 로컬 기준이면 **Include already-global arms (treat values as local)**을 체크합니다.
4. 변환 결과를 타임라인에서 확인합니다. 한 번의 Undo로 전체 변환을 되돌릴 수 있습니다.

기존 팔 회전 키와 상위 그룹의 회전 키 시간, 클립 시작·끝에서 최종 월드 회전을 계산합니다. 기존 키프레임 객체를 유지하고 필요한 부모 키 시간에만 회전 키를 추가합니다. 팔의 위치 키, 무기 및 카메라 키는 변경하지 않습니다. 기존 Quaternion Interpolation 설정은 유지하지만 변환된 팔 회전 키는 Linear로 설정되므로 키 사이의 보간 곡선은 달라질 수 있습니다. 60Hz로 모든 프레임을 베이크하지 않아 계속 편집하기 쉽습니다.

**Current frame only**를 선택하면 현재 타임라인 위치의 회전 키 하나만 각 팔에 추가하거나 변경합니다. 기존 키가 있는 경우 보간 방식도 유지합니다. 단, Blockbench의 Rotate in Global Space 설정은 개별 키가 아닌 회전 트랙 전체에 적용됩니다. 변환하지 않은 키의 값은 그대로여도 해당 키의 자세는 달라질 수 있습니다. 모든 기존 자세를 유지해야 할 때는 Selected animation을 사용하세요.

변환 후 키 시점의 실제 팔 방향을 비교하고 일치하지 않으면 변경을 되돌립니다. 전역 회전이 활성화된 팔은 기본적으로 건너뛰며, 위 체크박스를 선택하면 그 키 값을 로컬 회전으로 잠깐 해석해 변환합니다. 이미 변환된 전역 회전값을 다시 변환하면 자세가 달라지므로, 프레임별로 작업하는 경우 아직 변환하지 않은 기존 키프레임에서만 사용하세요. 블렌드 가중치가 1이 아닌 클립, 중복 시간이나 여러 데이터 포인트가 있는 팔 회전 키프레임은 안전하게 변환할 수 없으므로 오류를 표시합니다.

## 리그 규약

- `weapon_mesh`: 실제 검의 Extrude 큐브를 직접 포함하는 하나의 그룹입니다. 상위 `weapon`이나 `root` 그룹의 애니메이션도 포함됩니다.
- `blade_base`, `blade_tip`: 검의 칼날을 정의하는 선택적인 두 Locator 또는 Null Object입니다. 둘 다 `weapon_mesh`의 직접 자식이어야 합니다.
- `fp_camera`: Cameras 플러그인에서 생성한 하나의 Camera 요소입니다. 카메라나 부모가 움직이는 경우에도 최종 자세를 사용합니다.
- `right_arm`, `left_arm`: 각각 4×12×4의 회전하지 않은 큐브 하나를 직접 포함하는 그룹입니다. 큐브가 아닌 그룹에 애니메이션을 적용하세요. 피벗과 무관하게 큐브 중심의 위치 및 최종 회전을 내보냅니다.
- 검은 바닐라의 `item/generated` 모델을 런타임에서 2배 크기로 렌더링하는 현재 구조에 맞춰 32×32 UV 캔버스를 사용합니다. 각 큐브의 south UV가 실제 형상과 1:1로 대응해야 합니다.
- 직접 큐브의 개별 회전, 늘림, 팽창, 불일치하는 UV 중심 또는 애니메이션 스케일/전단/반사는 지원하지 않습니다. 잘못된 모델을 조용히 내보내지 않고 오류를 표시합니다.
- 애니메이션 이름은 소문자 영문, 숫자, `_`, `-`, `.`로 구성합니다. 동일한 파일 이름은 일괄 내보낼 수 없습니다.

실제 저장된 리그의 2026-12-05 백업(`backup_5.12.26_16.15_greatsword_viewm.bbmodel`)을 확인했습니다. 32개 검 큐브가 모두 텍스처 중심 `[16, 0, 2]`를 가리킵니다. `weapon_mesh.origin`은 `[6.5, -9.5, 1]`이므로 그룹 로컬 중심은 `[9.5, 9.5, 1]`입니다. 프로젝트 전체 UV 해상도가 16×16이지만 실제 텍스처 UV 해상도는 32×32입니다.

같은 리그의 최신 17:28 백업에서는 양팔 모두 4×12×4 큐브이며, 각 그룹 기준 로컬 큐브 중심은 `[0, -4, 0]`임을 확인했습니다.

런타임의 아이템 두께(2 모델 단위)와 백업의 Extrude 두께(1 모델 단위)는 차이가 있습니다. 중심과 회전 계산은 대응하지만 형상 두께까지 동일하게 만드는 기능은 아닙니다.

## JSON 규약

```json
{
  "duration": 0,
  "frames": [
    {
      "position": [0.4, -0.5, -1.2],
      "rotation": [0, 0, 0, 1],
      "cameraPosition": [0, 0, 0],
      "cameraRotation": [0, 0, 0, 1],
      "cameraFovOffset": 0,
      "rightArm": {
        "position": [0.5, -0.6, -0.8],
        "rotation": [0, 0, 0, 1]
      },
      "leftArm": {
        "position": [-0.2, -0.6, -0.8],
        "rotation": [0, 0, 0, 1]
      }
    }
  ],
  "notifies": [],
  "states": [],
  "blade": null
}
```

| 필드 | 의미 |
|---|---|
| `duration` | 초 단위 애니메이션 길이 |
| `position` | 현재 카메라 기준의 **텍스처 전체 중심**, 블록 단위 |
| `rotation` | 현재 카메라에 대한 무기의 최종 회전, quaternion XYZW |
| `cameraPosition` | Edit 기본 카메라의 로컬 좌표계에서 이동한 양, 블록 단위 |
| `cameraRotation` | Edit 기본 카메라로부터의 상대 회전, quaternion XYZW |
| `cameraFovOffset` | 애니메이션 FOV − 기본 FOV, 도 단위 |
| `rightArm` | 현재 카메라 기준 오른팔 큐브 중심 위치 및 최종 회전 (XYZ, XYZW) |
| `leftArm` | 현재 카메라 기준 왼팔 큐브 중심 위치 및 최종 회전 (XYZ, XYZW) |
| `notifies` | 단발 이벤트 배열, `{type, time}` |
| `states` | 지속 이벤트 배열, `{type, start, end}` |
| `blade` | 텍스처 중심 기준 칼날 소켓 `{base, tip}` (블록 단위 XYZ), 없으면 `null` |

Blockbench와 NeoForge 1.21.1 카메라의 로컬 좌표는 모두 +X 오른쪽, +Y 위쪽, -Z 전방입니다. 모델 단위 16을 1블록으로 변환합니다. 검의 고정 Z 45°와 부모 그룹의 변환은 이미 반영되므로 무기나 팔에 해당 회전을 다시 곱하지 않습니다. 카메라 오프셋에도 추가적인 X/Z 부호 반전이나 Y축 180° 회전을 적용하지 않습니다. 팔은 1배 크기로 렌더링하는 것을 전제로 합니다.

정확한 길이와 균등한 시간 간격을 보장하려고 `ceil(duration * 60)`개 구간의 시작과 끝을 모두 샘플링합니다. 3초는 181프레임, 2초는 121프레임입니다. 0초 정적 클립은 1프레임입니다. 길이가 1/60초 배수가 아닐 때도 샘플 간격은 1/60초 이하로 유지됩니다.

마지막 샘플은 항상 정확히 `duration`으로 평가합니다. 이전 버전에서 25/60초와 같은 길이는 곱셈·나눗셈의 부동소수점 오차로 종료 시간을 초과해 Play Once 애니메이션의 마지막 자세가 초기화될 수 있었습니다. 영향을 받은 `guard_enter`와 `guard_exit`는 1.5.1로 다시 내보내세요.

Blockbench가 계산한 보간 및 최종 그룹 행렬을 사용하며, 한 번에 한 애니메이션만 계산하므로 다른 재생 중인 애니메이션이 섞이지 않습니다. 카메라 FOV는 매 프레임 기본값을 복원하고 현재 키프레임 결과를 읽습니다. 기존 타임라인 시간, 재생 여부, 애니메이션 선택 및 씬 자세를 베이크 전 상태로 복원합니다.

현재 JSON 포맷은 무기와 양팔의 강체 변환, 카메라 트랙, 아래의 마커 이벤트와 칼날 소켓을 지원합니다. 팔 텍스처와 실제 모델은 Minecraft에서 렌더링하며, Blockbench의 사운드/파티클 채널 자체나 크기 애니메이션, 실제 월드 충돌 판정은 내보내지 않습니다. 실제 시간이나 외부 상태에 의존하는 Molang 표현식은 완전히 재현되지 않을 수 있습니다.

## Animation Notify 및 Notify State

Animate 모드에서 클립을 선택한 후 타임라인의 **Set Marker**(Ctrl+M)로 마커를 추가하고, 더블 클릭하여 이름을 설정합니다.

| 마커 이름 | 예시 시간(초) | 의미 |
|---|---:|---|
| `trail_start` | 0.40 | 잔상 활성화 시작 |
| `sound` | 0.45 | 효과음 이벤트 |
| `hit` | 0.50 | 단발 타격 시점 |
| `trail_end` | 1.00 | 잔상 활성화 종료 |
| `equip_sound` | 0.25 | 장착 클립의 장착 효과음 |

시간은 실제 공격 모션에 맞게 조정하면 됩니다. 같은 시점에 효과음과 타격이 필요하면 `sound+hit`처럼 한 마커에 합칠 수 있습니다. 유효한 이름의 기존 `hm:` 마커도 그대로 인식합니다. 구형 `hit_start`, `hit_end` 마커는 삭제하고 한 개의 `hit` 마커로 교체하세요. 구형 마커가 남아 있으면 Exporter가 오류를 표시합니다.

이 예시는 클립의 기존 `duration` 및 `frames`에 다음 데이터를 추가합니다.

```json
{
  "notifies": [
    {"type": "sound", "time": 0.45},
    {"type": "hit", "time": 0.5}
  ],
  "states": [
    {"type": "trail", "start": 0.4, "end": 1.0}
  ]
}
```

- 마커 시간은 초 단위 그대로 저장하며 프레임 번호로 변환하지 않습니다.
- 이벤트 이름이 아닌 일반 작업용 마커는 무시하며, 이벤트가 없는 클립은 두 배열을 빈 배열로 내보냅니다.
- 잔상 구간의 시작과 종료가 쌍을 이루어야 합니다. 두 `trail` 구간은 겹칠 수 없으며, 연속된다면 `trail_end+trail_start`로 연결할 수 있습니다.
- 애니메이션 길이 밖의 이벤트, 이벤트 마커에 결합된 지원하지 않는 이름, 누락된 시작 또는 종료, 길이가 0인 구간은 베이크 전에 오류로 표시합니다.
- 현재 서버의 피해 판정 시점은 `GreatswordAttack`에서 별도로 정의합니다. `hit` Notify를 옮겨도 서버의 타격 틱은 자동으로 변경되지 않습니다.
- `equip` 클립에서 장착 효과음을 원하는 시점에 `equip_sound` 마커를 설정합니다. 현재 런타임은 이 Notify로 장착음을 재생하고, 휘두름 소리는 서버에서 동기화합니다.

## 칼날 소켓 (Socket & Collision Rig)

1. Edit 모드에서 `weapon_mesh` 안에 Locator 또는 Null Object 두 개를 추가합니다.
2. `blade_base`는 손잡이 위 칼날 시작점에, `blade_tip`은 칼끝 중앙에 배치합니다.
3. 두 소켓은 각각 이름이 유일해야 하며, 별도의 키프레임이나 IK Target을 설정하지 않습니다. 무기 그룹이 움직이면 소켓도 함께 따라갑니다.
4. 클립을 다시 내보냅니다. 두 소켓이 모두 없으면 `blade: null`이 저장됩니다. 하나만 있거나 다른 그룹 아래에 있으면 오류가 발생합니다.

예를 들어 소켓의 텍스처 중심 기준 좌표는 다음과 같이 저장됩니다.

```json
{
  "blade": {
    "base": [-0.125, -0.25, 0],
    "tip": [-0.125, 0.875, 0]
  }
}
```

`blade`는 프레임마다 반복하지 않고 클립에 한 번만 저장합니다. 좌표는 `(소켓 위치 - 그룹 원점 - 그룹 로컬 텍스처 중심) / 16`이며, 이미 게임의 블록 단위로 환산되어 있습니다. 무기의 2배 렌더링 스케일을 소켓에 다시 적용하지 않습니다. Java에서는 이 좌표에 무기 Quaternion을 적용하고 무기 위치를 더해 현재 카메라 기준 칼날을 구할 수 있습니다. 기본 카메라 공간 복원은 카메라 상대 회전과 이동을 사용합니다.

칼날 양 끝의 위치는 Weapon Trail 등에 사용합니다. 현재 서버 공격 판정은 칼날 거리 대신 플레이어 전방 AABB를 사용합니다.

## 현재 런타임 호환성

[HeavyMetal 1d079ab](https://github.com/zinkaive/HeavyMetal/commit/1d079ab)의 `ViewmodelAnimation`은 무기, 카메라, 양팔, Notify, Notify State 및 BladeRig를 읽습니다.

1.5.0은 최신 런타임의 허용 타입과 일치하게 `notifies`에는 `sound`, `hit`, `equip_sound`를, `states`에는 `trail`만 기록합니다. 기존 Transform과 BladeRig의 규약은 유지됩니다. 구형 `hit` State가 들어 있는 공격 JSON은 새 런타임에서 로드되지 않으므로 공격 클립을 다시 내보내야 합니다.

## 검증

- 설치된 Blockbench 5.2.3 및 Cameras 1.2.2 소스를 확인했습니다.
- [Blockbench 플러그인 공식 안내](https://blockbench.net/wiki/docs/plugin/), [Blockbench 5.2.4 소스](https://github.com/JannisX11/blockbench/tree/a9603c8f144de07ef2fad03102fe0ef648ff014e), [Cameras 1.2.2 소스](https://github.com/JannisX11/blockbench-plugins/blob/3996b957c6c91725fb8a11bcd26161bc3f43632a/plugins/cameras.js)를 검토했습니다.
- 실제 리그의 UV 및 팔 큐브 자료와 설치된 Blockbench의 THREE 및 JSZip으로 Node.js에서 내보내기 동작, 행렬 및 quaternion, FOV, ZIP, 유효성 검사, 상태 복원을 검증합니다.
- 1.1.0의 자동 테스트는 양팔의 독립적인 회전, 카메라 상대 중심, 비정상적인 팔 리그 검출을 포함합니다.
- 1.2.0의 자동 테스트는 여러 마커의 정렬, 동시 이벤트, 구간 연결, 이벤트가 없는 클립, 잘못된 마커의 일괄 내보내기 차단을 포함합니다. 설치된 Blockbench 5.2.3의 마커 API와 시간 규약도 확인했습니다.
- 1.3.0에서는 설치된 Blockbench의 Locator/Null Object 실제 위치 규약을 확인했고, 소켓 좌표로부터 재구성한 모든 베이크 프레임의 위치가 씬 소켓 위치와 일치하는 것 및 잘못된 소켓 설정 차단을 테스트했습니다.
- 1.4.0에서는 단독 및 결합 `hit` Notify, `trail` 구간, 구형 `hit_start/end` 마커의 검증을 테스트했습니다.
- 1.5.0에서는 장착 효과음 Notify의 내보내기와 시간 검증을 테스트했습니다.
- 1.5.1에서는 25/60초 Play Once 클립이 26개 프레임을 내보내며 정확한 최종 자세를 유지하는 것을 회귀 테스트합니다.
- 1.6.0에서는 [Blockbench의 전역 회전 및 보간 구현](https://github.com/JannisX11/blockbench/blob/v5.2.3/js/animations/timeline_animators.js#L375-L399)을 기준으로 Euler/Quaternion 팔 키 변환, 키 시점 자세 유지, 선택/일괄 작업 및 Undo 경계를 테스트합니다.
- 1.6.1에서는 현재 프레임의 자세 보존, 다른 키프레임 값 및 보간 유지, 클립 범위 검사도 테스트합니다.
- 1.6.2에서는 전역 회전이 켜진 상태에서 기존 로컬 키를 프레임별로 변환하는 경우와 샘플링 실패 시 전역 회전 설정 복원을 테스트합니다.
- **Blockbench UI에서 실제 설치하거나 내보내기를 실행하지 않았으며 Minecraft도 실행하지 않았습니다.** 자동 테스트의 편집기 API 부분은 테스트 더블입니다.

재현하려면 이 폴더에서 다음 명령을 실행합니다. 테스트에는 Blockbench Desktop의 `resources/app.asar`와 Node.js가 필요합니다. 기본 설치 경로와 다르면 `BLOCKBENCH_ASAR` 환경 변수에 실제 경로를 지정하세요. 플러그인 자체를 설치할 때 npm이나 Node.js는 별도로 필요하지 않습니다.

```powershell
npm run check
npm test
```
