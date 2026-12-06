-- 재고 조정 번호(ADJ-{연도}-{순번})용 시퀀스. 여러 번 실행해도 안전함
CREATE SEQUENCE IF NOT EXISTS adjustment_no_seq START WITH 1 INCREMENT BY 1;
