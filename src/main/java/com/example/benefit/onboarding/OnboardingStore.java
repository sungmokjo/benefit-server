package com.example.benefit.onboarding;

import com.example.benefit.common.enums.OnboardingStatus;
import com.example.benefit.common.enums.OnboardingStep;
import com.example.benefit.common.enums.Segment;
import com.example.benefit.domain.member.repository.MemberRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.OffsetDateTime;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

/**
 * 온보딩 응답의 영속화·상태전이·조립을 모은 공유 저장소 (설계 5.4).
 * 온보딩 서비스와 프로필 서비스가 이것을 통해 같은 저장소를 읽고 쓴다.
 */
@Service
public class OnboardingStore {

    private final MemberOnboardingRepository headerRepo;
    private final MemberOnboardingAnswerRepository answerRepo;
    private final OnboardingAnswersCodec codec;
    private final MemberRepository memberRepository;

    public OnboardingStore(MemberOnboardingRepository headerRepo,
                           MemberOnboardingAnswerRepository answerRepo,
                           OnboardingAnswersCodec codec, MemberRepository memberRepository) {
        this.headerRepo = headerRepo;
        this.answerRepo = answerRepo;
        this.codec = codec;
        this.memberRepository = memberRepository;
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

        String enc = codec.encrypt(answers);
        answerRepo.findByMemberIdAndStep(memberId, step).ifPresentOrElse(
                existing -> {
                    existing.replaceAnswers(enc);
                    answerRepo.save(existing);
                },
                () -> answerRepo.save(MemberOnboardingAnswerEntity.create(memberId, step, enc)));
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
                    Map<String, Object> answers = new LinkedHashMap<>(codec.decrypt(existing.getAnswersEnc()));
                    answers.put(key, value);
                    existing.replaceAnswers(codec.encrypt(answers));
                    answerRepo.save(existing);
                },
                () -> answerRepo.save(MemberOnboardingAnswerEntity.create(
                        memberId, step, codec.encrypt(new LinkedHashMap<>(Map.of(key, value))))));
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
            out.put(e.getStep(), codec.decrypt(e.getAnswersEnc()));
        }
        return out;
    }

    /**
     * API-025: 질문 key 하나를 모든 단계 응답에서 지운다(단계 행은 남겨 '응답함' 상태 유지). 지웠으면 true.
     */
    @Transactional
    public boolean removeAnswer(Long memberId, String key) {
        memberRepository.lock(memberId);
        boolean removed = false;
        for (MemberOnboardingAnswerEntity e : answerRepo.findByMemberId(memberId)) {
            Map<String, Object> answers = new LinkedHashMap<>(codec.decrypt(e.getAnswersEnc()));
            if (answers.containsKey(key)) {
                answers.remove(key);
                e.replaceAnswers(codec.encrypt(answers));
                answerRepo.save(e);
                removed = true;
            }
        }
        return removed;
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
