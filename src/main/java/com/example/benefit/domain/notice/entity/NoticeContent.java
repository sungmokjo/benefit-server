package com.example.benefit.domain.notice.entity;

import java.util.List;

/**
 * 운영자가 등록·수정하는 공지 내용.
 *
 * @param text 본문. 임시 저장에서 비워 두면 빈 문자열
 * @param linkLabel 링크가 없으면 null
 * @param linkUrl 링크가 없으면 null
 */
public record NoticeContent(String title, NoticeCategory category, String text, String linkLabel, String linkUrl,
                            List<Long> attachmentIds, boolean pinned) {
}
