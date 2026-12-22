package com.example.benefit.common.audit;

import org.springframework.data.repository.Repository;

/** 감사 로그는 저장만 한다(조회·수정·삭제 메서드를 두지 않는다). */
interface AuditLogRepository extends Repository<AuditLog, Long> {

    AuditLog save(AuditLog log);
}
