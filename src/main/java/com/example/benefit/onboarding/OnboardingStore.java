package com.example.benefit.onboarding;

import com.example.benefit.common.enums.OnboardingStatus;
import com.example.benefit.common.enums.OnboardingStep;
import com.example.benefit.common.enums.Segment;
import com.example.benefit.domain.member.repository.MemberRepository;
import com.example.benefit.domain.profile.service.ProfileAttributes;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 온보딩 응답의 영속화·상태전이·조립을 모은 공유 저장소 (설계 5.4).
 * 온보딩 서비스와 프로필 서비스가 이것을 통해 같은 저장소를 읽고 쓴다.
 */
@Service
public class OnboardingStore {

    /** 시간이 지나면 달라지는 답과 그대로 쓰는 달 수. 임신은 열 달이면 끝나고, 1년 이내라던 출산도 1년이 넘는다. */
    private static final Map<String, Integer> VALID_MONTHS = Map.of("pregnancyStatus", 6);
    /** {@link #VALID_MONTHS}의 답을 언제 했는지 답과 함께 암호화해 두는 자리. 답이 아니므로 {@link #allAnswers}에서 뺀다. */
    private static final String ANSWERED_ON = "_answeredOn";

    private final MemberOnboardingRepository headerRepo;
    private final MemberOnboardingAnswerRepository answerRepo;
    private final OnboardingAnswersCodec codec;
    private final MemberRepository memberRepository;
    private final Clock clock;

    public OnboardingStore(MemberOnboardingRepository headerRepo,
                           MemberOnboardingAnswerRepository answerRepo,
                           OnboardingAnswersCodec codec, MemberRepository memberRepository, Clock clock) {
        this.headerRepo = headerRepo;
        this.answerRepo = answerRepo;
        this.codec = codec;
        this.memberRepository = memberRepository;
        this.clock = clock;
    }

    /** 진행 상태·세그먼트·갱신 시각. 헤더가 없으면 미시작/기본 세그먼트, segment가 NULL이면 DEFAULT로 보정. */
    public record Header(OnboardingStatus status, Segment segment, OffsetDateTime updatedAt) {
    }

    /** API-016/019: 단계 응답을 암호화해 통째로 교체 저장(upsert). 완료가 아니면 진행 중으로 올린다. */
    @Transactional
    public void saveStep(Long memberId, OnboardingStep step, Map<String, Object> answers) {
        memberRepository.lock(memberId);
        MemberOnboardingEntity header = headerRepo.findById(memberId)
                .orElseGet(() -> MemberOnboardingEntity.create(memberId));
        header.markInProgress();
        headerRepo.save(header);

        answerRepo.findByMemberIdAndStep(memberId, step).ifPresentOrElse(
                existing -> {
                    existing.replaceAnswers(encrypt(answers, codec.decrypt(existing.getAnswersEnc())));
                    answerRepo.save(existing);
                },
                () -> answerRepo.save(MemberOnboardingAnswerEntity.create(memberId, step, encrypt(answers, Map.of()))));
    }

    /**
     * 질문 key 하나를 해당 단계에 머지 저장한다(단계 전체를 교체하는 {@link #saveStep}과 달리 나머지 key는 보존).
     * 보완 질문 응답(ONB-04)이 단일 필드만 되쓸 때 쓴다. 온보딩 진행 상태(헤더)는 건드리지 않는다.
     */
    @Transactional
    public void putAnswer(Long memberId, OnboardingStep step, String key, Object value) {
        memberRepository.lock(memberId);
        answerRepo.findByMemberIdAndStep(memberId, step).ifPresentOrElse(
                existing -> {
                    Map<String, Object> before = new LinkedHashMap<>(codec.decrypt(existing.getAnswersEnc()));
                    before.remove(key); // 같은 답이어도 지금 다시 답한 것이다
                    Map<String, Object> answers = new LinkedHashMap<>(before);
                    answers.put(key, value);
                    existing.replaceAnswers(encrypt(answers, before));
                    answerRepo.save(existing);
                },
                () -> answerRepo.save(MemberOnboardingAnswerEntity.create(
                        memberId, step, encrypt(Map.of(key, value), Map.of()))));
    }

    /** API-017: 완료로 전환. completed_at은 최초 1회만 기록(멱등). */
    @Transactional
    public void complete(Long memberId) {
        memberRepository.lock(memberId);
        MemberOnboardingEntity header = headerRepo.findById(memberId)
                .orElseGet(() -> MemberOnboardingEntity.create(memberId));
        header.markCompleted();
        headerRepo.save(header);
    }

    /** 단계 → (질문 key → 값) 전체. 복호화해 조립한다. */
    @Transactional(readOnly = true)
    public Map<OnboardingStep, Map<String, Object>> allAnswers(Long memberId) {
        Map<OnboardingStep, Map<String, Object>> out = new EnumMap<>(OnboardingStep.class);
        for (MemberOnboardingAnswerEntity e : answerRepo.findByMemberId(memberId)) {
            Map<String, Object> answers = new LinkedHashMap<>(codec.decrypt(e.getAnswersEnc()));
            answers.remove(ANSWERED_ON);
            out.put(e.getStep(), answers);
        }
        return out;
    }

    /**
     * 답을 암호화한다. {@link #VALID_MONTHS}의 답에는 답한 날을 함께 적는다. 내 정보 화면은 고치지 않은 답까지 단계를 통째로 보내므로,
     * 답이 전과 같으면 전에 답한 날을 그대로 둔다.
     *
     * @param before 지금 저장된 응답(답한 날 포함)
     */
    private String encrypt(Map<String, Object> answers, Map<String, Object> before) {
        Map<String, Object> stored = new LinkedHashMap<>(answers == null ? Map.of() : answers);
        stored.remove(ANSWERED_ON);
        Map<String, String> days = new LinkedHashMap<>();
        for (String key : VALID_MONTHS.keySet()) {
            Object value = stored.get(key);
            // '모름'·'응답 안 함'은 시간이 지나도 달라질 것이 없다
            if (!ProfileAttributes.isUnanswered(value)) {
                String today = LocalDate.now(clock).toString();
                days.put(key, value.equals(before.get(key)) ? answeredOn(before).getOrDefault(key, today) : today);
            }
        }
        if (!days.isEmpty()) {
            stored.put(ANSWERED_ON, days);
        }
        return codec.encrypt(stored);
    }

    @SuppressWarnings("unchecked")
    private static Map<String, String> answeredOn(Map<String, Object> stored) {
        return (Map<String, String>) stored.getOrDefault(ANSWERED_ON, Map.of());
    }

    /**
     * API-025: 질문 key 하나를 모든 단계 응답에서 지운다(단계 행은 남겨 '응답함' 상태 유지). 지웠으면 true.
     */
    @Transactional
    public boolean removeAnswer(Long memberId, String key) {
        memberRepository.lock(memberId);
        boolean removed = false;
        for (MemberOnboardingAnswerEntity e : answerRepo.findByMemberId(memberId)) {
            Map<String, Object> before = codec.decrypt(e.getAnswersEnc());
            if (before.containsKey(key)) {
                Map<String, Object> answers = new LinkedHashMap<>(before);
                answers.remove(key);
                e.replaceAnswers(encrypt(answers, before));
                answerRepo.save(e);
                removed = true;
            }
        }
        return removed;
    }

    /**
     * 답한 지 오래되어 지금은 다를 답을 지운다({@link #VALID_MONTHS}). 지우면 판정이 입력하지 않은 것으로 보고 다시 묻는다.
     */
    @Transactional
    public void removeExpired(Long memberId) {
        memberRepository.lock(memberId);
        LocalDate today = LocalDate.now(clock);
        List<String> expired = answerRepo.findByMemberId(memberId).stream()
                .flatMap(e -> answeredOn(codec.decrypt(e.getAnswersEnc())).entrySet().stream())
                .filter(day -> !LocalDate.parse(day.getValue()).plusMonths(VALID_MONTHS.get(day.getKey())).isAfter(today))
                .map(Map.Entry::getKey)
                .toList();
        expired.forEach(key -> removeAnswer(memberId, key));
    }

    /** API-026 탈퇴: 회원의 응답·진행 상태를 모두 지운다. */
    @Transactional
    public void deleteAll(Long memberId) {
        answerRepo.deleteAll(answerRepo.findByMemberId(memberId));
        headerRepo.findById(memberId).ifPresent(headerRepo::delete);
    }

    /** 응답 행이 있는 단계 집합(행 존재 = 응답됨). */
    @Transactional(readOnly = true)
    public Set<OnboardingStep> answeredSteps(Long memberId) {
        Set<OnboardingStep> steps = EnumSet.noneOf(OnboardingStep.class);
        for (MemberOnboardingAnswerEntity e : answerRepo.findByMemberId(memberId)) {
            steps.add(e.getStep());
        }
        return steps;
    }

    /** 진행 헤더. 없으면 (NOT_STARTED, DEFAULT, null). */
    @Transactional(readOnly = true)
    public Header header(Long memberId) {
        return headerRepo.findById(memberId)
                .map(h -> new Header(
                        h.getStatus(),
                        h.getSegment() == null ? Segment.DEFAULT : h.getSegment(),
                        h.getUpdatedAt()))
                .orElse(new Header(OnboardingStatus.NOT_STARTED, Segment.DEFAULT, null));
    }
}
