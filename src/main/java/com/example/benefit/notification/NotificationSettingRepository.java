package com.example.benefit.notification;

import org.springframework.data.jpa.repository.JpaRepository;

/**
 * 알림 설정 리포지토리. PK = 회원 ID.
 */
public interface NotificationSettingRepository extends JpaRepository<NotificationSettingEntity, Long> {
}
