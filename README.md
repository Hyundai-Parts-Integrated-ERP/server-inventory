# server-inventory

## DB 스키마
- 스키마는 Flyway가 관리함. 마이그레이션 파일은 `src/main/resources/db/migration`에 있음
- Hibernate는 `ddl-auto: validate`로 엔티티와 DB가 같은지 확인만 하고, 다르면 앱이 기동에 실패함
- 엔티티를 바꾸면 새 파일(`V2__설명.sql`)을 추가함. 이미 적용된 파일은 수정하지 않음

## 로컬 DB 초기화
- 예전에 `ddl-auto`로 만든 테이블이 남아 있으면 Flyway가 기동에 실패하므로 볼륨을 지우고 다시 만듦
- 로컬 DB의 데이터가 모두 삭제됨

```bash
docker compose down -v
docker compose up -d
```
