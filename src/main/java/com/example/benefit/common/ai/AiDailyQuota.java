package com.example.benefit.common.ai;

import java.time.Clock;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/**
 * AI를 하루에 몇 번 불렀는지 센다. 한 사람이 되풀이 요청하거나 정책 화면이 한꺼번에 많이 열려도 비용이 정해 둔 만큼만 들게 한다.
 * 서버 메모리에서만 세므로 서버를 다시 켜면 처음부터 센다.
 * 서버 한 대를 전제로 한다(지금 배포는 docker compose의 server 하나). 여러 대로 늘리면 실제 한도가 '한도 × 서버 수'가 되니,
 * 그때는 DB나 Redis처럼 함께 쓰는 저장소에서 세도록 바꿔야 한다.
 */
@Component
@RequiredArgsConstructor
public class AiDailyQuota {

    private final Clock clock;
    private final Map<String, Integer> used = new HashMap<>();
    private LocalDate countedOn;

    /**
     * 오늘 한도가 남았으면 한 번 쓴 것으로 세고 true.
     *
     * @param what 따로 셀 대상. 예: "summary", "example:회원 ID"
     */
    public synchronized boolean tryUse(String what, int limit) {
        LocalDate today = LocalDate.now(clock);
        if (!today.equals(countedOn)) {
            used.clear();
            countedOn = today;
        }
        int count = used.getOrDefault(what, 0);
        if (count >= limit) {
            return false;
        }
        used.put(what, count + 1);
        return true;
    }
}
