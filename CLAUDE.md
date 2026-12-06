# usan 프로젝트 개발 가이드

## 공통 Agent 지침

@AGENTS.md

- 이 문서와 공통 지침이 충돌하면 `AGENTS.md`의 우선순위를 따른다.
- 퍼블리셔 스타일 비교·시안 작업 또는 `chore/publisher-style-preview` 브랜치에서는 작업 전에 `.agents/publisher.md`를 반드시 읽고 허용된 변경 범위를 따른다.

## 프로젝트 개요
- 프로젝트명: usan (우리 동네 부동산)
- 목적: 지도 기반으로 내 주변 중개사 찾기 및 중개사에게 내 매물 보내기 서비스 제공
- 주요 사용자:
    - 건물주 / 임대사업자
    - 공인중개사

## 현재 개발 방향
- MVC 패턴에 집중
- 과도한 설계보다 빠른 개발 우선

## 기술 스택
- Java 17+
- Spring Boot 3.5.x
- Gradle
- Thymeleaf
- Spring Data JPA
- MySQL
- IDE: IntelliJ
- 인프라: AWS EC2

## 패키지 규칙
- base package: com.usanmap.usan
- 현재 구조 최대한 유지
- MVC 구조 유지

## 개발 원칙
- 컨트롤러는 최대한 얇게 유지
- 비즈니스 로직은 서비스에 위치
- Repository는 데이터 접근만 담당
- 단순 조회는 Spring Data 파생 쿼리를 우선하고, 복잡한 조회는 인접 코드의 JPQL·projection·native SQL 방식을 따른다.
- QueryDSL은 현재 의존성과 구현이 없으므로 별도 기술 결정 없이 도입하지 않는다.
- 불필요한 추상화 금지

## Thymeleaf 규칙
- templates 디렉토리 사용
- static 리소스는 css/js/img로 분리
- 퍼블리셔 HTML 구조 최대한 유지
- 필요한 부분만 th:* 적용

## API 규칙
- RESTful 구조 지향
- 페이지 컨트롤러와 API 분리
- DTO는 필요할 때만 분리

## Git 규칙
- 파일 변경 전에 `dev`에서 `<type>/<kebab-case-summary>` 작업 브랜치를 생성
- `main`, `dev`에 직접 변경하거나 커밋하지 않음
- 작업 브랜치에서 검증 후 `dev` 대상 PR 생성
- Conventional Commits 사용
    - feat: 새로운 기능 추가
    - fix: 버그 수정
    - docs: 문서 수정
    - style: 코드 스타일 변경
    - refactor: 기능 변화 없는 코드 리팩토링
    - perf: 성능 개선
    - test: 테스트 코드 추가 또는 수정
    - chore: 빌드 및 설정 변경
    - revert: 이전 커밋 되돌리기

## Claude Code 응답 규칙
- 먼저 변경 이유 설명
- 최소 변경 코드 제안
- 전체 구조 갈아엎지 말 것
- 기존 코드 스타일 유지
- 불확실한 내용은 명시
- 여러 방법 있으면 하나 추천

## 목표
1. 안정성
2. 빠른 개발 속도
3. 유지보수 용이성
4. 최소한의 변경
