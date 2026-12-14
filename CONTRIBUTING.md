# H2Orestart 기여 안내

H2Orestart에 관심을 가져 주셔서 감사합니다. 버그 제보와 코드 기여 모두 환영합니다.

## 버그 제보

- [Issues](https://github.com/ebandal/H2Orestart/issues)에 올려 주세요.
- LibreOffice 버전, 운영체제, H2Orestart 버전을 적어 주세요.
- 가능하면 문제가 생기는 한글 문서(hwp/hwpx)와, 한글에서 보이는 모습의 화면 캡처를 함께 올려 주세요.
- **문서를 올리기 전에 개인정보와 민감한 내용을 지워 주세요.** 로그에도 문서 내용 일부가 남을 수 있으니 확인 후 첨부해 주세요.

## 코드 기여

### 시작하기 전에

- 큰 변경은 먼저 이슈로 방향을 맞춘 뒤 작업하면 좋습니다.
- 풀 리퀘스트 하나에는 한 가지 주제만 담아 주세요. 여러 문제를 고쳤다면 나누어 올려 주시면 검토가 빨라집니다.

### 코드 규칙

- **Java 8 문법과 API만 씁니다.** LibreOffice가 쓰는 Java 버전이 다양하기 때문입니다. `javac --release 8`로 컴파일되는지 확인해 주세요.
- 기존 코드의 들여쓰기와 이름 짓는 방식을 따라 주세요.
- 한컴 문서 형식의 근거(공개 문서의 항목, 확인한 한글 버전 등)가 있으면 주석이나 풀 리퀘스트 설명에 적어 주세요.

### 확인

- 고친 문서를 LibreOffice에서 열어 한글에서 보이는 모습과 비교해 주세요.
- 고친 내용과 관계없는 다른 문서가 달라지지 않았는지도 확인해 주세요.
- 풀 리퀘스트 설명에 무엇을 고쳤는지, 어떤 문서로 확인했는지 적어 주세요.

### 다른 프로젝트의 코드

다른 프로젝트의 코드를 가져왔다면 출처와 라이선스를 풀 리퀘스트에 밝혀 주세요. GPL v3와 맞지 않거나 [CLA](CLA.md)의 권리를 줄 수 없는 조건의 코드는 받을 수 없습니다.

## 라이선스와 CLA

H2Orestart는 GNU GPL v3로 공개되며, 관리자가 별도의 상용 라이선스로도 제공할 수 있습니다(이중 라이선스).

그래서 **처음 기여하실 때 [기여자 라이선스 동의서(CLA)](CLA.md)에 동의해 주셔야 풀 리퀘스트를 병합할 수 있습니다.**

- 저작권은 기여자에게 그대로 남습니다. 저작권 양도가 아닙니다.
- 관리자는 기여 코드를 GPL v3 공개판에 넣고, 상용 라이선스를 포함한 다른 조건으로도 배포할 수 있게 됩니다.
- 받아들인 기여는 GPL v3 공개판에도 계속 포함됩니다.

동의 방법: 풀 리퀘스트에 아래 문장을 댓글로 남겨 주세요. 한 번 동의하면 이후의 기여에도 적용됩니다.

```
CLA.md 버전 1.0 을 읽었으며, 이 풀 리퀘스트와 앞으로의 기여에 대해 동의합니다.
I have read CLA.md version 1.0 and agree to it for this and my future contributions.
```

README 오타 수정처럼 아주 작은 변경도 같습니다. 동의가 어려우시면 풀 리퀘스트에 말씀해 주세요.

---

## Contributing (English summary)

- **Bugs:** open an issue with your LibreOffice / OS / H2Orestart versions and, if possible, the HWP/HWPX file and a screenshot of how Hancom Office shows it. Remove personal or sensitive content first.
- **Code:** one topic per pull request; Java 8 syntax and APIs only (`javac --release 8`); follow the existing style; compare the result with Hancom Office and check unrelated documents for regressions.
- **Third-party code:** state its source and license. Code that is incompatible with GPL v3 or cannot be licensed under the [CLA](CLA.md) cannot be accepted.
- **License and CLA:** H2Orestart is GPL v3 and may also be offered under a separate commercial license. Before your first pull request can be merged, please agree to the [Contributor License Agreement](CLA.md) by posting the statement above as a comment. You keep your copyright; the agreement covers your future contributions too.
