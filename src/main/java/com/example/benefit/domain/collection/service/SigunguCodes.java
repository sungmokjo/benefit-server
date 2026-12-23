package com.example.benefit.domain.collection.service;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * 지금 쓰는 시·군·구 코드표(5자리 = 시도 2자리 + 3자리). 행정표준코드관리시스템(code.go.kr) 법정동코드를 2026-12-23에 조회했고,
 * 없어진 코드(인천 중구·동구·서구, 청원군)는 뺐다. 구가 있는 시는 시와 그 구가 모두 있다('수원시', '수원시 장안구').
 * 세종은 시·군·구가 없어 여기에 없다. 행정구역이 바뀌면 이 표를 고친다.
 */
final class SigunguCodes {

    /** 한 줄은 '시도:코드이름,코드이름…' */
    private static final String TABLE = """
            11:110종로구,140중구,170용산구,200성동구,215광진구,230동대문구,260중랑구,290성북구
            11:305강북구,320도봉구,350노원구,380은평구,410서대문구,440마포구,470양천구,500강서구
            11:530구로구,545금천구,560영등포구,590동작구,620관악구,650서초구,680강남구,710송파구
            11:740강동구
            12:110목포시,130여수시,150순천시,170나주시,190광양시,210동구,240서구,270남구,300북구
            12:330광산구,710담양군,720곡성군,730구례군,740고흥군,750보성군,760화순군,770장흥군
            12:780강진군,790해남군,800영암군,810무안군,820함평군,830영광군,840장성군,850완도군
            12:860진도군,870신안군
            26:110중구,140서구,170동구,200영도구,230부산진구,260동래구,290남구,320북구,350해운대구
            26:380사하구,410금정구,440강서구,470연제구,500수영구,530사상구,710기장군
            27:110중구,140동구,170서구,200남구,230북구,260수성구,290달서구,710달성군,720군위군
            28:125제물포구,155영종구,177미추홀구,185연수구,200남동구,237부평구,245계양구,275서해구
            28:290검단구,710강화군,720옹진군
            30:110동구,140중구,170서구,200유성구,230대덕구
            31:110중구,140남구,170동구,200북구,710울주군
            41:110수원시,111수원시 장안구,113수원시 권선구,115수원시 팔달구,117수원시 영통구
            41:130성남시,131성남시 수정구,133성남시 중원구,135성남시 분당구,150의정부시
            41:170안양시,171안양시 만안구,173안양시 동안구,190부천시,192부천시 원미구,194부천시 소사구
            41:196부천시 오정구,210광명시,220평택시,250동두천시,270안산시,271안산시 상록구
            41:273안산시 단원구,280고양시,281고양시 덕양구,285고양시 일산동구,287고양시 일산서구
            41:290과천시,310구리시,360남양주시,370오산시,390시흥시,410군포시,430의왕시,450하남시
            41:460용인시,461용인시 처인구,463용인시 기흥구,465용인시 수지구,480파주시,500이천시
            41:550안성시,570김포시,590화성시,591화성시 만세구,593화성시 효행구,595화성시 병점구
            41:597화성시 동탄구,610광주시,630양주시,650포천시,670여주시,800연천군,820가평군
            41:830양평군
            43:110청주시,111청주시 상당구,112청주시 서원구,113청주시 흥덕구,114청주시 청원구
            43:130충주시,150제천시,720보은군,730옥천군,740영동군,745증평군,750진천군,760괴산군
            43:770음성군,800단양군
            44:130천안시,131천안시 동남구,133천안시 서북구,150공주시,180보령시,200아산시
            44:210서산시,230논산시,250계룡시,270당진시,710금산군,760부여군,770서천군,790청양군
            44:800홍성군,810예산군,825태안군
            47:110포항시,111포항시 남구,113포항시 북구,130경주시,150김천시,170안동시,190구미시
            47:210영주시,230영천시,250상주시,280문경시,290경산시,730의성군,750청송군,760영양군
            47:770영덕군,820청도군,830고령군,840성주군,850칠곡군,900예천군,920봉화군,930울진군
            47:940울릉군
            48:120창원시,121창원시 의창구,123창원시 성산구,125창원시 마산합포구,127창원시 마산회원구
            48:129창원시 진해구,170진주시,220통영시,240사천시,250김해시,270밀양시,310거제시
            48:330양산시,720의령군,730함안군,740창녕군,820고성군,840남해군,850하동군,860산청군
            48:870함양군,880거창군,890합천군
            50:110제주시,130서귀포시
            51:110춘천시,130원주시,150강릉시,170동해시,190태백시,210속초시,230삼척시,720홍천군
            51:730횡성군,750영월군,760평창군,770정선군,780철원군,790화천군,800양구군,810인제군
            51:820고성군,830양양군
            52:110전주시,111전주시 완산구,113전주시 덕진구,130군산시,140익산시,180정읍시
            52:190남원시,210김제시,710완주군,720진안군,730무주군,740장수군,750임실군,770순창군
            52:790고창군,800부안군
            """;

    /** 코드 → 이름('수원시 장안구'). 코드 순서 */
    private static final Map<String, String> NAMES = new TreeMap<>();
    /** 시도 코드 + 이름 → 코드 */
    private static final Map<String, String> CODES = new HashMap<>();

    static {
        TABLE.lines().forEach(line -> {
            String sido = line.substring(0, 2);
            for (String entry : line.substring(3).split(",")) {
                String code = sido + entry.substring(0, 3);
                String name = entry.substring(3);
                NAMES.put(code, name);
                CODES.put(sido + name, code);
            }
        });
    }

    private SigunguCodes() {
    }

    /** 시도 안에서 그 이름인 시·군·구('마포구', '마포구청', '수원시 장안구')의 코드. 모르면 null */
    static String codeOf(String sido, String name) {
        String code = CODES.get(sido + name);
        return code == null && name.endsWith("청") ? CODES.get(sido + name.substring(0, name.length() - 1)) : code;
    }

    /** 코드의 이름. 모르면 null */
    static String nameOf(String code) {
        return NAMES.get(code);
    }

    /** 시도의 시·군·구와 구 전체. 코드 → 이름(코드 순서) */
    static Map<String, String> namesOf(String sido) {
        Map<String, String> names = new TreeMap<>(NAMES);
        names.keySet().removeIf(code -> !code.startsWith(sido));
        return names;
    }

    /** 시도의 시·군·구. 구가 있는 시는 시만 들어 있다. */
    static List<String> of(String sido) {
        return NAMES.entrySet().stream()
                .filter(entry -> entry.getKey().startsWith(sido) && !entry.getValue().contains(" "))
                .map(Map.Entry::getKey)
                .toList();
    }

    /** 구가 있는 시의 코드(장안구 41111 → 수원시 41110). 구가 아니면 그대로 */
    static String cityOf(String code) {
        String name = NAMES.get(code);
        int space = name == null ? -1 : name.indexOf(' ');
        return space < 0 ? code : CODES.get(code.substring(0, 2) + name.substring(0, space));
    }

    /** 시에 있는 구. 구가 없는 시·군·구거나 모르는 코드면 빈 목록 */
    static List<String> districtsOf(String city) {
        String name = NAMES.get(city);
        return name == null ? List.of() : NAMES.entrySet().stream()
                .filter(entry -> entry.getKey().startsWith(city.substring(0, 2)) && entry.getValue().startsWith(name + " "))
                .map(Map.Entry::getKey)
                .toList();
    }
}
