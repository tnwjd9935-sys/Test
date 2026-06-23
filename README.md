# TCP Engine — Netty TCP Server 검증용 최소 프로젝트

Spring Boot 4.x + JDK 21 + Netty 기반 **TCP Server 적합성 검증(PoC)** 프로젝트입니다.

## 검증 목표

>> 기존 Java Socket Server 기능을 Spring Boot + Netty로 대체 가능한지 검증

## 현재 검증 범위

- TCP 접속
- 전문 수신
- 길이헤더 처리
- 거래키(txKey) 추출
- 응답 전송
- 소켓 종료

## 아직 포함하지 않음 (이후 단계)

- Netty Client / 외부 연동
- DB / JPA / Redis / MQ
- 암호화 / 업무 로직

## 전문 규격

```
[8자리 길이헤더][16자리 거래키(txKey)][본문]
```

| 필드 | 설명 |
|------|------|
| 8자리 헤더 | body의 **byte 길이** (txKey 16 + 본문) |
| 16자리 txKey | 거래 추적 키 (로그 추적에 사용) |
| 본문 | 실제 데이터 (EUC-KR) |

### 요청 예시

```
00000100
2025061600000001
HELLO...
```

### 응답 예시

```
00000018
2025061600000001
OK
```

## 로그

txKey 기준 단계별 로그만 출력합니다.

```
socket accepted remote=127.0.0.1
[txKey=2025061600000001] frame read complete totalBytes=... bodyBytes=...
[txKey=2025061600000001] response write start
[txKey=2025061600000001] response write end elapsedMs=...
[txKey=2025061600000001] socket close start
[txKey=2025061600000001] socket close end
[txKey=2025061600000001] total elapsedMs=...
```

## 패키지 구조

```
com.example.tcpengine
├─ TcpEngineApplication
├─ config       (NettyProperties, NettyConfiguration)
├─ server       (NettyTcpServer, NettyServerInitializer, TcpRequestHandler)
├─ frame        (LengthHeaderFrameDecoder, TcpFrame)
├─ security     (AllowedIpChecker)
└─ logging      (SocketStepLogger)
```

## 기존 Socket 기능 대응

| 기존 Socket | Netty |
|-------------|-------|
| `read(8)` + 본문 read | `LengthHeaderFrameDecoder` |
| `setSoTimeout()` | `ReadTimeoutHandler` |
| IP 검증 | `allow-ip-list` |
| `SO_LINGER` | `ChannelOption.SO_LINGER` |
| `SO_REUSEADDR` | `ChannelOption.SO_REUSEADDR` |
| `TCP_NODELAY` | `ChannelOption.TCP_NODELAY` |
| `write` + `flush` | `writeAndFlush()` |
| `close()` | `channel.close()` |

## 설정 (application.yml)

```yaml
netty:
  server:
    port: 9000
    min-frame-length: 80
    max-body-length: 10485760
    idle-timeout-seconds: 30
```

### 최소 전문 길이 정책

- 설정: `netty.server.min-frame-length=80`
- 검증 기준: **Header 8Byte를 포함한 전체 전문(Frame) 길이**
- `frameLength = 8 + bodyLength`
- `frameLength < 80` 이면 WARN 로그 출력 후 연결 종료 (StackTrace 없음)

```
Receive Msg Minimum Size Fail - remote=127.0.0.1 frameLength=59 minFrameLength=80 bodyLength=51
```

## 실행

```bash
mvn spring-boot:run
```

## 테스트 (PowerShell)

```powershell
$charset = [System.Text.Encoding]::GetEncoding("EUC-KR")
$ascii = [System.Text.Encoding]::ASCII

$txKey = "2025061600000001"
$reserved = " " * 56
$payload = "HELLO" + (" " * 23)

$txKeyBytes = $ascii.GetBytes($txKey)
$reservedBytes = $ascii.GetBytes($reserved)
$payloadBytes = $charset.GetBytes($payload)
$body = $txKeyBytes + $reservedBytes + $payloadBytes

$header = "{0:D8}" -f $body.Length
$frame = $ascii.GetBytes($header) + $body

$client = New-Object System.Net.Sockets.TcpClient("127.0.0.1", 9000)
$stream = $client.GetStream()
$stream.Write($frame, 0, $frame.Length)

$hdr = New-Object byte[] 8
$stream.Read($hdr, 0, 8) | Out-Null
$len = [int][System.Text.Encoding]::ASCII.GetString($hdr)
$resp = New-Object byte[] $len
$read = 0
while ($read -lt $len) { $read += $stream.Read($resp, $read, $len - $read) }
$charset.GetString($resp)
$client.Close()
```

예상 응답: `2025061600000001OK`
