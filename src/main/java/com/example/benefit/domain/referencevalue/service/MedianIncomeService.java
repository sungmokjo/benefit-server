package com.example.benefit.domain.referencevalue.service;

import com.example.benefit.domain.referencevalue.dto.MedianIncome;
import com.example.benefit.domain.referencevalue.dto.MedianIncomeTableResponse;
import com.example.benefit.domain.referencevalue.dto.MedianIncomeTableResponse.Row;
import com.example.benefit.domain.referencevalue.dto.MedianIncomeTableResponse.YearTable;
import com.example.benefit.domain.referencevalue.dto.ReferenceSource;
import com.example.benefit.domain.referencevalue.entity.ReferenceStatus;
import com.example.benefit.domain.referencevalue.entity.ReferenceType;
import com.example.benefit.domain.referencevalue.entity.ReferenceValue;
import com.example.benefit.domain.referencevalue.entity.ReferenceValueRow;
import com.example.benefit.domain.referencevalue.repository.ReferenceValueRepository;
import com.example.benefit.common.error.ApiException;
import com.example.benefit.common.error.ErrorCode;
import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.stream.Stream;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 승인된(ACTIVE) 기준중위소득 조회. 적용 시작일 전의 다음 연도 기준은 예고로만 함께 준다.
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class MedianIncomeService {

    private final ReferenceValueRepository referenceValueRepository;
    private final Clock clock;

    /**
     * 오늘 적용 중인 기준과, 고시돼 적용을 기다리는 다음 기준(있으면).
     * 현재 기준이나 그 가구원 수의 값이 없으면 REFERENCE_VALUE_NOT_FOUND. 다음 기준에만 값이 없으면 다음 기준을 뺀다.
     */
    public List<MedianIncome> currentAndNext(int householdSize) {
        LocalDate today = LocalDate.now(clock);
        List<ReferenceValue> active = activeMedianIncomes();
        ReferenceValue current = currentOf(active, today).orElseThrow(MedianIncomeService::notFound);

        List<MedianIncome> result = new ArrayList<>();
        result.add(toMedianIncome(current, householdSize, today).orElseThrow(MedianIncomeService::notFound));
        nextOf(active, today)
                .flatMap(next -> toMedianIncome(next, householdSize, today))
                .ifPresent(result::add);
        return result;
    }

    public MedianIncome forYear(int year, int householdSize) {
        LocalDate today = LocalDate.now(clock);
        return yearOf(activeMedianIncomes(), year, today)
                .flatMap(value -> toMedianIncome(value, householdSize, today))
                .orElseThrow(MedianIncomeService::notFound);
    }

    /** 적용 중인 기준과 고시된 다음 기준 중 그 가구원 수 값이 있는 것. 없으면 빈 목록(예외 없음). */
    public List<MedianIncome> publishedFor(int householdSize) {
        LocalDate today = LocalDate.now(clock);
        List<ReferenceValue> active = activeMedianIncomes();
        return Stream.of(currentOf(active, today), nextOf(active, today))
                .flatMap(Optional::stream)
                .map(value -> toMedianIncome(value, householdSize, today))
                .flatMap(Optional::stream)
                .toList();
    }

    /** 그 연도 기준. 기준이나 그 가구원 수 값이 없으면 empty(판단 불가 처리용). */
    public Optional<MedianIncome> findForYear(int year, int householdSize) {
        LocalDate today = LocalDate.now(clock);
        return yearOf(activeMedianIncomes(), year, today).flatMap(value -> toMedianIncome(value, householdSize, today));
    }

    /** 적용 중인 기준. 기준이나 그 가구원 수 값이 없으면 empty(예외 대신, 판단 불가 처리용). */
    public Optional<MedianIncome> findCurrent(int householdSize) {
        LocalDate today = LocalDate.now(clock);
        return currentOf(activeMedianIncomes(), today).flatMap(value -> toMedianIncome(value, householdSize, today));
    }

    /** 적용 중·예고된 기준의 모든 금액(AI 출력 숫자 검증용). 없으면 빈 목록. */
    public List<Long> publishedAmounts() {
        LocalDate today = LocalDate.now(clock);
        List<ReferenceValue> active = activeMedianIncomes();
        return Stream.of(currentOf(active, today), nextOf(active, today))
                .flatMap(Optional::stream)
                .flatMap(value -> value.getRows().stream())
                .map(row -> row.amount())
                .distinct()
                .toList();
    }

    /** API-032 기준표. years가 없으면 적용 중인 연도와 고시된 다음 연도. 등록되지 않은 연도는 뺀다. */
    public MedianIncomeTableResponse table(List<Integer> years) {
        LocalDate today = LocalDate.now(clock);
        List<ReferenceValue> active = activeMedianIncomes();
        List<ReferenceValue> selected = years == null
                ? Stream.of(currentOf(active, today), nextOf(active, today)).flatMap(Optional::stream).toList()
                : years.stream().distinct().map(year -> yearOf(active, year, today)).flatMap(Optional::stream).toList();

        List<YearTable> tables = selected.stream().map(MedianIncomeService::toTable).toList();
        String sourceUrl = selected.isEmpty() ? null : selected.getFirst().getSourceUrl();
        return new MedianIncomeTableResponse(tables, ReferenceSource.medianIncome(sourceUrl));
    }

    private List<ReferenceValue> activeMedianIncomes() {
        return referenceValueRepository
                .findByRefTypeAndStatus(ReferenceType.MEDIAN_INCOME, ReferenceStatus.ACTIVE).stream()
                .sorted(Comparator.comparing(ReferenceValue::getEffectiveFrom))
                .toList();
    }

    private static Optional<ReferenceValue> currentOf(List<ReferenceValue> active, LocalDate today) {
        return active.stream().filter(value -> value.isEffectiveOn(today)).findFirst();
    }

    private static Optional<ReferenceValue> nextOf(List<ReferenceValue> active, LocalDate today) {
        return active.stream().filter(value -> value.getEffectiveFrom().isAfter(today)).findFirst();
    }

    /** 한 해에 기준이 여럿이면(연중 개정) 오늘 적용 중인 것, 없으면 가장 늦게 시작하는 것. */
    private static Optional<ReferenceValue> yearOf(List<ReferenceValue> active, int year, LocalDate today) {
        List<ReferenceValue> ofYear = active.stream().filter(value -> value.getYear() == year).toList();
        if (ofYear.isEmpty()) {
            return Optional.empty();
        }
        return ofYear.stream().filter(value -> value.isEffectiveOn(today)).findFirst()
                .or(() -> Optional.of(ofYear.getLast()));
    }

    private static Optional<MedianIncome> toMedianIncome(ReferenceValue value, int householdSize, LocalDate today) {
        return value.amountFor(householdSize)
                .map(amount -> new MedianIncome(value.getYear(), value.getEffectiveFrom(), householdSize, amount,
                        value.isEffectiveOn(today), value.getSourceUrl()));
    }

    private static YearTable toTable(ReferenceValue value) {
        List<Row> rows = value.getRows().stream()
                .filter(row -> row.bracket() == null)
                .sorted(Comparator.comparingInt(row -> row.householdSize()))
                .map(row -> new Row(row.householdSize(), row.amount(), halfOf(row)))
                .toList();
        return new YearTable(value.getYear(), value.getEffectiveFrom(), rows);
    }

    /** 고시표의 50% 금액. 등록되지 않았으면 기준액의 절반을 반올림한다. */
    static long halfOf(ReferenceValueRow row) {
        return row.halfAmount() != null ? row.halfAmount() : (row.amount() + 1) / 2;
    }

    private static ApiException notFound() {
        return new ApiException(ErrorCode.REFERENCE_VALUE_NOT_FOUND);
    }
}
