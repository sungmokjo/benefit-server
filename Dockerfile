FROM gradle:9.4-jdk21 AS builder

WORKDIR /app
COPY . .
RUN gradle bootJar --no-daemon

FROM eclipse-temurin:21-jre-jammy
WORKDIR /app

# 서류 검토에서 사진·스캔 PDF의 글자를 읽는 프로그램
RUN apt-get update \
    && apt-get install -y --no-install-recommends tesseract-ocr tesseract-ocr-kor poppler-utils \
    && rm -rf /var/lib/apt/lists/*

# DB에 한국 시간으로 저장하므로 서버도 한국 시간이어야 한다. UTC면 읽은 시각이 9시간씩 밀린다
ENV TZ=Asia/Seoul
# 회원이 올린 파일을 여는 프로그램은 권한 없는 계정으로 실행하고 메모리 1GB, CPU 60초까지만 쓰게 한다
ENV OCR_RUN_WITH="setpriv --reuid=nobody --regid=nogroup --clear-groups --no-new-privs prlimit --as=1073741824 --cpu=60"

COPY --from=builder /app/build/libs/*.jar app.jar

EXPOSE 8080

ENTRYPOINT ["java", "-jar", "app.jar"]
