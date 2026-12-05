# HeavyMetal Animation Exporter

HeavyMetal의 대검 1인칭 애니메이션을 Blockbench에서 JSON으로 내보내는 로컬 플러그인입니다. Java 코드나 별도의 콘솔 스크립트를 수정할 필요가 없습니다.

## 설치 및 사용

1. Blockbench Desktop 5.2.3 이상에서 **File → Plugins**를 엽니다.
2. **Cameras** 플러그인을 설치하고 활성화합니다.
3. Plugins 창의 **Load Plugin from File** 버튼(파일 아이콘)을 눌러 같은 폴더의 **heavy_metal_exporter.js**를 선택합니다. 파일 이름은 그대로 유지하세요.
4. 대검 `.bbmodel` 프로젝트를 열고 **Animate** 모드로 전환합니다.
5. **File → Export → Export HeavyMetal Animations...**를 선택합니다.
6. 애니메이션을 선택합니다. 현재 선택한 애니메이션이 기본값입니다. **All animations (ZIP)**를 선택하면 모든 클립을 개별 JSON으로 묶어 저장합니다.
7. `idle.json`, `attack_01.json`을 다음 폴더에 배치합니다. ZIP을 선택했다면 압축을 풀고 해당 JSON 파일들을 복사합니다.

```text
src/main/resources/assets/heavy_metal/animations/greatsword/
```

게임을 실행 중이라면 리소스 리로드(F3 + T)를 통해 변경된 무기 애니메이션을 읽을 수 있습니다. 기존 리소스 파일은 플러그인이 자동으로 덮어쓰지 않습니다.

## 리그 규약

- `weapon_mesh`: 실제 검의 Extrude 큐브를 직접 포함하는 하나의 그룹입니다. 상위 `weapon`이나 `root` 그룹의 애니메이션도 포함됩니다.
- `fp_camera`: Cameras 플러그인에서 생성한 하나의 Camera 요소입니다. 카메라나 부모가 움직이는 경우에도 최종 자세를 사용합니다.
- 검은 바닐라의 `item/generated` 모델을 런타임에서 2배 크기로 렌더링하는 현재 구조에 맞춰 32×32 UV 캔버스를 사용합니다. 각 큐브의 south UV가 실제 형상과 1:1로 대응해야 합니다.
- 직접 큐브의 개별 회전, 늘림, 팽창, 불일치하는 UV 중심 또는 애니메이션 스케일/전단/반사는 지원하지 않습니다. 잘못된 모델을 조용히 내보내지 않고 오류를 표시합니다.
- 애니메이션 이름은 소문자 영문, 숫자, `_`, `-`, `.`로 구성합니다. 동일한 파일 이름은 일괄 내보낼 수 없습니다.

실제 저장된 리그의 2026-12-05 백업(`backup_5.12.26_16.15_greatsword_viewm.bbmodel`)을 확인했습니다. 32개 검 큐브가 모두 텍스처 중심 `[16, 0, 2]`를 가리킵니다. `weapon_mesh.origin`은 `[6.5, -9.5, 1]`이므로 그룹 로컬 중심은 `[9.5, 9.5, 1]`입니다. 프로젝트 전체 UV 해상도가 16×16이지만 실제 텍스처 UV 해상도는 32×32입니다.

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
      "cameraFovOffset": 0
    }
  ]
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

Blockbench의 카메라 로컬 좌표는 +X 오른쪽, +Y 위쪽, -Z 전방입니다. 모델 단위 16을 1블록으로 변환합니다. 이 좌표는 무기를 직접 렌더링하는 HeavyMetal의 뷰 공간 규약과 맞으므로 검의 고정 Z 45°를 별도로 더하지 않습니다. 향후 월드 카메라에 적용할 때 필요한 Minecraft 내부 카메라 축 변환은 런타임에서 수행해야 합니다.

정확한 길이와 균등한 시간 간격을 보장하려고 `ceil(duration * 60)`개 구간의 시작과 끝을 모두 샘플링합니다. 3초는 181프레임, 2초는 121프레임입니다. 0초 정적 클립은 1프레임입니다. 길이가 1/60초 배수가 아닐 때도 샘플 간격은 1/60초 이하로 유지됩니다.

Blockbench가 계산한 보간 및 최종 그룹 행렬을 사용하며, 한 번에 한 애니메이션만 계산하므로 다른 재생 중인 애니메이션이 섞이지 않습니다. 카메라 FOV는 매 프레임 기본값을 복원하고 현재 키프레임 결과를 읽습니다. 기존 타임라인 시간, 재생 여부, 애니메이션 선택 및 씬 자세를 베이크 전 상태로 복원합니다.

현재 JSON 포맷은 무기의 단일 강체 변환과 카메라 트랙에 한정합니다. 팔 모델, 애니메이션 컨트롤러 간 전환, 사운드/파티클, 크기 애니메이션, 벽 충돌은 내보내지 않습니다. 실제 시간이나 외부 상태에 의존하는 Molang 표현식은 완전히 재현되지 않을 수 있습니다.

## 현재 런타임 호환성

[HeavyMetal 6c7ae40](https://github.com/zinkaive/HeavyMetal/tree/6c7ae40eae9f737baf7cdeed5201b2685f4ed9b0)의 `ViewmodelAnimation.Frame`은 현재 `position`, `rotation`만 읽습니다. Gson은 추가 카메라 필드를 무시하므로 기존 무기 애니메이션을 읽는 JSON 규약은 유지됩니다.

**카메라 데이터도 파일에 포함되지만 현재 Java 런타임에서는 재생되지 않습니다.** 실제 월드 카메라의 위치, 회전, FOV를 애니메이팅하려면 이전 대화의 카메라 확장을 런타임에 구현해야 합니다. 그때 `GreatswordHandRenderer`에 카메라 상대 무기 회전을 한 번 더 적용하지 마세요.

## 검증

- 설치된 Blockbench 5.2.3 및 Cameras 1.2.2 소스를 확인했습니다.
- [Blockbench 플러그인 공식 안내](https://blockbench.net/wiki/docs/plugin/), [Blockbench 5.2.4 소스](https://github.com/JannisX11/blockbench/tree/a9603c8f144de07ef2fad03102fe0ef648ff014e), [Cameras 1.2.2 소스](https://github.com/JannisX11/blockbench-plugins/blob/3996b957c6c91725fb8a11bcd26161bc3f43632a/plugins/cameras.js)를 검토했습니다.
- 실제 리그의 UV 자료와 설치된 Blockbench의 THREE 및 JSZip으로 Node.js에서 내보내기 동작, 행렬 및 quaternion, FOV, ZIP, 유효성 검사, 상태 복원을 검증합니다.
- 현재 프로젝트에서 컴파일된 `ViewmodelAnimation.Clip`과 `Frame`에 Gson 2.10.1로 카메라 필드가 포함된 예시 JSON을 역직렬화하여 기존 무기 데이터가 읽히는 것을 확인했습니다.
- **Blockbench UI에서 실제 설치하거나 내보내기를 실행하지 않았으며 Minecraft도 실행하지 않았습니다.** 자동 테스트의 편집기 API 부분은 테스트 더블입니다.

재현하려면 이 폴더에서 다음 명령을 실행합니다. 테스트에는 Blockbench Desktop의 `resources/app.asar`와 Node.js가 필요합니다. 기본 설치 경로와 다르면 `BLOCKBENCH_ASAR` 환경 변수에 실제 경로를 지정하세요. 플러그인 자체를 설치할 때 npm이나 Node.js는 별도로 필요하지 않습니다.

```powershell
npm run check
npm test
```
