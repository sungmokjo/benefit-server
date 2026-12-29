# 자격 판정 규칙 파일 (ADM-01)

정책의 자격 조건을 JSON 파일로 적으면, 서버가 그 조건과 회원 정보를 비교해 "신청 가능성 높음", "대상 아님" 같은 판정을 냅니다.
규칙 파일이 없는 정책은 "공식 공고 확인 필요"로 나옵니다(대상 지역이 다르면 "대상 아님").

- 위치: `src/main/resources/rules/`. 두 가지로 둘 수 있습니다. 한 정책의 규칙은 한 곳에만 적습니다.
  - **지역 묶음** `rules/regions/`: 여러 정책을 지역별로 묶은 파일. 이름은 지역 코드로 시작합니다(`11440.json`은 마포구, `00-…`은 전국).
    정책을 찾을 때는 `sourcePolicyId`나 정책 이름으로 폴더에서 검색합니다.
  - **정책 하나짜리** `rules/원천-원천 정책 ID.json`. 예: `YOUTH_CENTER-20250101005400210001.json`. 영문·숫자·`_`·`-`가 아닌 글자는 `_`로 바꿉니다.
- DB의 정책 번호는 서버마다 달라서 쓰지 않습니다.

## 순서

1. **초안을 만듭니다.** 수집한 정책이 있는 DB를 환경 변수 `DB_URL`, `DB_USERNAME`, `DB_PASSWORD`로 알려주고 실행합니다. DB는 읽기만 합니다.

   ```powershell
   ./gradlew ruleDrafts --args="YOUTH_CENTER:20250101005400210001 GOV24:000000465790"
   ```

   `build/rule-drafts/`에 초안(`.json`)과 원문·확인할 것(`.txt`)이 생깁니다. 이 폴더는 git에 올라가지 않습니다.
2. **원문과 대조해 채웁니다.** 초안은 정부24 지원조건 코드나 온통청년 나이만 옮긴 것이라 틀리거나 빠진 조건이 있을 수 있습니다.
   조건마다 `excerpt`를 채우고, 코드에 없는 조건을 더하고, `examples`를 적어 지역 파일의 `policies`에 넣거나 파일 하나로 둡니다.
3. **PR을 올립니다.** 작성자가 아닌 사람 1명이 원문과 대조해 승인합니다. AI로 만든 초안도 그대로 합치지 않습니다.
4. **합치면 배포되면서 반영됩니다.** 서버가 시작할 때와 수집이 끝난 뒤 파일을 DB(`eligibility_rules`)에 맞추고, 규칙이 바뀐 정책만 다시 판정합니다.
   되돌리려면 PR을 revert합니다. 파일이나 지역 파일 안의 정책을 지우면 그 정책의 규칙도 내려갑니다.

## 형식

```json
{
  "source": "YOUTH_CENTER",
  "sourcePolicyId": "20250101005400210001",
  "policyName": "청년 월세 지원",
  "version": 1,
  "sourceUrl": "https://공식 공고 주소",
  "rules": { "logic": "AND", "conditions": [
    { "field": "age", "operator": "BETWEEN", "value": [19, 39], "core": true, "excerpt": "만 19~39세" },
    { "logic": "OR", "conditions": [
      { "field": "employmentStatus", "operator": "EQ", "value": "SEEKING", "core": true, "excerpt": "미취업자 또는 대학생" },
      { "field": "enrollmentStatus", "operator": "EQ", "value": "ENROLLED", "core": true, "excerpt": "미취업자 또는 대학생" }
    ] },
    { "field": "householdMonthlyIncome", "operator": "LTE", "value": 150, "unit": "MEDIAN_PERCENT", "refYear": 2027,
      "core": true, "excerpt": "기준중위소득 150% 이하" }
  ] },
  "unstructured": [
    { "excerpt": "타 주거지원 사업 수혜자 제외", "note": "회원 정보에 없어 기관 확인 필요" }
  ],
  "examples": [
    { "profile": { "age": 25, "employmentStatus": "SEEKING", "householdSize": 1, "householdMonthlyIncome": 1000000 },
      "expected": "NEEDS_INFO" },
    { "profile": { "age": 45 }, "expected": "NOT_ELIGIBLE" }
  ]
}
```

지역 묶음 파일은 위 내용을 `policies`에 여러 개 넣습니다. `area`는 파일을 여는 사람이 볼 지역 이름입니다.

```json
{ "area": "서울특별시 마포구", "policies": [ { "source": "GOV24", … }, { "source": "YOUTH_CENTER", … } ] }
```

| 키 | 뜻 |
|---|---|
| `version` | 1부터. 내용을 고치면 1 올립니다. 화면에 판정 규칙 버전으로 나갑니다 |
| `rules` | 맨 위는 `AND`입니다. "또는"은 `conditions` 안에 `OR` 묶음으로 넣고, 묶음 안에 묶음은 넣을 수 없습니다. 묶음에서 하나라도 맞으면 화면에는 맞은 조건만 나옵니다 |
| `core` | `true`면 못 맞출 때 "대상 아님", `false`면 "일부 조건 미충족"입니다. 한 `OR` 묶음에서는 같아야 합니다 |
| `excerpt` | 근거가 되는 원문. **수집한 원문(초안의 `.txt`)에서 그대로 옮깁니다.** 화면에 보이고, 원문이 바뀌었는지도 이것으로 압니다 |
| `name` | 화면에 보일 조건 이름. 없으면 아래 표의 이름을 씁니다 |
| `unstructured` | 회원 정보와 비교할 수 없는 조건. "확인 필요"로 나옵니다. 소득에 대한 조건이면 `field`에 소득 항목을 적습니다(안 적으면 비교표와 소득 비교 화면에 "소득 기준 없음"으로 나옵니다) |
| `note` | 검수하는 사람에게 남기는 메모. 화면에는 나오지 않습니다. `unstructured`에는 `name`과 `note` 중 하나는 적습니다 |
| `examples` | 기대 판정표. 조건에 맞는 회원과 맞지 않는 회원을 하나씩은 적습니다. 신청 기간은 상시, 지역은 전국으로 보고 판정합니다 |

`expected`에는 `LIKELY`(신청 가능성 높음), `NEEDS_INFO`(추가 정보 확인 필요), `PARTIAL`(일부 조건 미충족), `NOT_ELIGIBLE`(대상 아님)을 씁니다.
`unstructured`가 하나라도 있으면 다른 조건을 다 맞춰도 `NEEDS_INFO`입니다.
화면에서는 회원이 더 답할 것이 있으면 "추가 정보 확인 필요", 답할 것이 없고 공고를 봐야만 알 수 있으면 "공고 확인 필요"로 나뉩니다. 파일에는 둘 다 `NEEDS_INFO`로 적습니다.

### 쓸 수 있는 항목

| `field` | 이름 | `operator` | 값 |
|---|---|---|---|
| `age` | 나이 | EQ, IN, BETWEEN, GTE, LTE | 만 나이(정수) |
| `gender` | 성별 | EQ, IN | MALE, FEMALE |
| `sigunguCode` | 거주 지역 | EQ, IN | 시·도 두 자리(`"11"`)나 시·군·구 다섯 자리(`"11440"`). 적으면 정책의 대상 지역 대신 이것으로만 봅니다 |
| `householdSize` | 가구원 수 | EQ, IN, BETWEEN, GTE, LTE | 정수 |
| `householdType` | 가구 형태 | EQ, IN | ONE_PERSON, SINGLE_PARENT, MULTI_CHILD, GRANDPARENT, GENERAL |
| `childCount` | 자녀 수 | EQ, IN, BETWEEN, GTE, LTE | 정수. 0은 자녀 없음 |
| `youngestChildAge` | 막내 자녀의 나이 | BETWEEN, LTE | 만 나이(0~40). 자녀가 없으면 미충족이라 `childCount`를 따로 적지 않아도 됩니다. 조손가구는 키우는 손주의 나이로 답합니다 |
| `householdMonthlyIncome` | 가구 소득 | LTE | 기준중위소득 대비 %. `unit`에 `MEDIAN_PERCENT`, 기준 연도가 있으면 `refYear` |
| `recognizedIncome` | 소득인정액 | LTE | 위와 같음 |
| `welfareStatus` | 수급 자격 | EQ, IN | LIVELIHOOD_OR_MEDICAL(생계·의료급여), HOUSING_OR_EDUCATION(주거·교육급여), NEAR_POOR(차상위계층), NONE(해당 없음) |
| `kosafBracket` | 학자금 지원구간 | EQ, IN, BETWEEN, GTE, LTE | GA, NA, DA, RA, MA(낮은 구간부터) |
| `enrollmentStatus` | 재학 상태 | EQ, IN | ENROLLED, ON_LEAVE, GRADUATING, GRADUATED, NOT_ENROLLED |
| `schoolType` | 학교 종류 | EQ, IN | HIGH_SCHOOL, JUNIOR_COLLEGE, UNIVERSITY, GRADUATE_SCHOOL, CYBER_UNIVERSITY |
| `grade` | 학년 | EQ, IN, BETWEEN, GTE, LTE | 정수 |
| `employmentStatus` | 취업 상태 | EQ, IN | EMPLOYED, SEEKING, NOT_SEEKING, SELF_EMPLOYED |
| `workField` | 하는 일이나 준비하는 일 | EQ, IN | FARMING(농업·어업·임업), BUSINESS(사업·창업), ART(예술 활동), NONE(해당 없음). 준비 중인 사람도 고릅니다 |
| `maritalStatus` | 혼인 상태 | EQ, IN | SINGLE, MARRIED |
| `pregnancyStatus` | 본인이나 배우자의 임신·출산 | EQ, IN | PREGNANT(임신 중), AFTER_BIRTH(출산한 지 1년 이내), AFTER_LOSS(유산·사산한 지 1년 이내), PREPARING(임신 준비 중, 난임 치료 포함), NONE(해당 없음). 민감정보입니다 |
| `housingType` | 주거 형태 | EQ, IN | MONTHLY_RENT, JEONSE, OWNED, WITH_PARENTS, DORMITORY, RENT_FREE |
| `homeless`, `disability`, `veteran`, `multicultural`, `northKoreanDefector`, `separateHousehold` | 무주택, 장애, 국가보훈, 다문화, 북한이탈주민, 세대 분리 | EQ | true, false |

회원은 가구 형태를 하나만 고릅니다. 그래서 한부모·다자녀·조손처럼 겹칠 수 있는 형태를 요구하는데 그중 다른 것을 골랐으면
"미충족"이 아니라 "확인 필요"로 판정합니다(자녀가 둘인 한부모가 "다자녀"를 골랐을 수 있습니다).
하는 일(`workField`)도 하나만 고르므로, 다른 일을 골랐으면 "확인 필요"입니다. "해당 없음"을 골랐을 때만 "미충족"입니다.
자녀 나이는 막내가 태어난 연월만 묻습니다. 막내가 기준보다 어리면 위 자녀가 기준에 드는지 알 수 없어 "확인 필요"입니다.
조손가구가 어른인 자녀로 답했으면 "미충족"이 아니라 손주의 나이로 다시 묻습니다.
수급 자격을 답하지 않았어도 소득이 많으면 주거·교육급여나 차상위계층은 아니라고 봅니다. 의료급여는 소득을 보지 않고도 받을 수 있어 그렇게 보지 않습니다.
생계·의료급여를 받는다고 답한 회원은 소득인정액이 기준중위소득 50% 조건을 넘어도 "확인 필요"입니다.
임신·출산(`pregnancyStatus`)은 임신 주수나 출산한 날짜까지 묻지 않습니다. 그래서 임신했거나 출산·유산·사산한 회원은 적은 값과 달라도 "확인 필요"이고,
"해당 없음"이나 "임신 준비 중"을 골랐을 때만 "미충족"입니다. 이 답은 여섯 달이 지나면 지우고 다시 묻습니다.
값에는 그 상태면 확실히 되는 것만 적습니다. 다음을 지킵니다.

- **출산 축하금, 산후조리비처럼 출산을 돕는 정책은 막내 나이만 적지 않습니다.** `youngestChildAge`와 `pregnancyStatus` `AFTER_BIRTH`를 `OR`로 묶습니다.
  막내 나이만 적으면 첫아이를 임신한 회원이 "자녀 없음"으로 빠집니다.
- 원문에 유산·사산도 지원한다고 적혀 있을 때만 `AFTER_LOSS`를 적습니다.
- 입양 가정, 영유아 부모, 가임기 여성, 신혼부부처럼 **임신·출산이 아니어도 되는 길이 있으면 이 조건만 적지 않습니다.** 자녀 나이로 옮길 수 있으면 `OR`로 묶고, 아니면 `unstructured`에 둡니다.
- 임신 몇 주부터, 출산 후 며칠까지 같은 기간은 `unstructured`에 둡니다.

### "공고 확인 필요"를 줄이려면

`unstructured`에 하나라도 적으면 다른 조건을 다 맞춰도 화면에 "공고 확인 필요"로 나옵니다. 그래서 적기 전에 다음을 봅니다.

- **항목으로 옮길 수 있는 부분은 먼저 `conditions`에 적습니다.** "초등학생 자녀를 둔 저소득 농가"에서 자녀 나이, 수급 자격, 하는 일을 옮겨 두면,
  글로 남는 조건이 있어도 대상이 아닌 회원에게는 나오지 않습니다.
- **대상을 여러 줄로 적은 정책은 한 줄만 옮기지 않습니다.** "기초생활수급자 / 자립준비청년"에서 수급 자격만 적으면 자립준비청년이 빠집니다.
  옮길 수 없는 줄이 있으면 그 조건은 적지 않고 `unstructured`에 둡니다.
- **이미 옮긴 조건을 다시 적은 글, 신청 방법, 지원 내용은 `unstructured`에 넣지 않습니다.** 자격이 아닙니다.
- **신청하는 사람이 부모일 때만 자녀 나이를 적습니다.** 손주를 돌보는 조부모, 돌봄 종사자, 시설이나 단체, 위탁가정이 받는 정책은 자기 자녀의 나이와 관계없습니다.
  "만 24세 이하"가 자녀가 아니라 산모의 나이일 때도 있습니다. "고등학교에 다니면 18세가 넘어도 된다"처럼 예외가 있으면 예외까지 받는 나이를 적습니다.
- **그 자격을 새로 주는 정책에는 그 자격을 적지 않습니다.** 의료급여나 교육급여를 신청하는 사람은 아직 수급자가 아닙니다.

### 원문을 옮길 때 자주 틀리는 것

수집한 정부24 정책 약 1만 건의 지원조건 코드를 원문과 비교하고, 규칙을 쓰면서 확인한 것입니다.

- **나이 코드는 믿을 수 없습니다.** 원문에 없는 나이가 많습니다. 그래서 초안 도구는 원문에 있는 나이만 옮기고, 나머지는 `.txt`에 적습니다.
- **소득 코드는 구간이 넓습니다.** 60%도 75% 구간으로 나옵니다. 원문의 비율로 고칩니다.
- 장애·보훈·한부모·다문화 같은 대상 코드는 대체로 맞지만(하나만 켜진 코드는 95% 이상), 무주택은 68%만 원문에 있었습니다.
- **본인 소득과 가구 소득은 다릅니다.** 회원 정보에는 가구 소득만 있습니다. "연 소득 5천만원 이하"처럼 본인 소득이나 금액으로 된 기준은 `unstructured`에 넣습니다.
- **예외가 있는 조건은 `core`를 `false`로 둡니다.** "단, 병역 기간 최대 6년 인정"처럼 못 맞춰도 될 수 있으면 "대상 아님"으로 끊지 않습니다.
- **출생연도로 정한 나이**("1986년생~2007년생")는 만 나이와 최대 한 살 어긋납니다. `core`를 `false`로 두고 `unstructured`에 출생연도를 적습니다.
- **대상 지역은 따로 적지 않아도 됩니다.** 정책의 대상 지역과 회원 거주지가 다르면 자동으로 "대상 아님"입니다. 다음 두 경우에만 `sigunguCode`를 적습니다.
  - 수집한 지역이 틀렸을 때.
  - 그 지역에 살지 않아도 받을 수 있을 때. 부모 주소, 관내 학교·직장, 전입 예정으로도 되는 정책은 `core`를 `false`로 적어 "대상 아님"으로 끊지 않습니다.

## 검사와 운영

- `RuleFilesTest`가 모든 규칙 파일의 형식과 기대 판정표를 검사합니다. PR의 CI에서도 돌기 때문에 틀린 파일은 합칠 수 없습니다.
- 그래도 잘못된 파일이 서버에 들어가면 그 파일만 건너뛰고 `[ops-alert]` 로그를 남깁니다. 이미 넣어 둔 규칙은 그대로 씁니다.
  지역 묶음 파일은 한 정책만 틀려도 파일 전체를 건너뜁니다.
- 아직 수집하지 않은 정책의 파일은 건너뛰고, 수집이 끝나면 다시 맞춥니다.
- 수집한 원문이 바뀌어 `excerpt`가 원문에 없으면, 그 규칙으로 계속 판정하되 화면에 재검수 중으로 표시하고 `[ops-alert]` 로그를 남깁니다.
  원문과 다시 대조해 파일을 고치면 표시가 사라집니다.
