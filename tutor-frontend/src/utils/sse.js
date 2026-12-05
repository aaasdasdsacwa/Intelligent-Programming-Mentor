/**
 * 大模型 SSE 流解析（阶段6）
 *
 * 后端用 SseUtils 把每个 token 编码成 JSON 字符串字面量再发送，
 * 因此这里按行取出 data: 后 JSON.parse 还原，Markdown 里的换行与代码块不会丢。
 *
 * @param {string} url        接口地址
 * @param {object} body       请求体
 * @param {object} handlers   { onToken(text), onEvent(name, payload) }
 * @returns {Promise<void>}   流结束后 resolve；网络异常时 reject
 */
export async function streamSse(url, body, handlers = {}) {
  const { onToken, onEvent } = handlers

  const response = await fetch(url, {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify(body)
  })

  // 后端抛异常时会被 GlobalExceptionHandler 转成 JSON BaseResponse 且 HTTP 仍是 200。
  // 这里不校验 content-type 的话，下面的解析器一个 token 都取不到却又正常结束，
  // 页面会永远停在"思考中"而拿不到任何错误信息，所以必须先把非 SSE 响应拦下来。
  const contentType = response.headers.get('content-type') || ''
  if (!response.ok || !contentType.includes('text/event-stream') || !response.body) {
    throw new Error(await readErrorMessage(response))
  }

  const reader = response.body.getReader()
  const decoder = new TextDecoder('utf-8')
  let buffer = ''        // 缓冲区：网络拆包可能把一行切成两半
  let pendingEvent = null // 当前事件名，空行表示一个事件块结束

  while (true) {
    const { done, value } = await reader.read()
    if (done) break

    buffer += decoder.decode(value, { stream: true })
    const lines = buffer.split('\n')
    buffer = lines.pop() || ''

    for (const rawLine of lines) {
      const line = rawLine.replace(/\r$/, '')
      if (!line) {
        pendingEvent = null
        continue
      }
      if (line.startsWith('event:')) {
        pendingEvent = line.slice(6).trim()
        continue
      }
      if (!line.startsWith('data:')) {
        continue
      }

      const payloadText = line.slice(5).trimStart()
      let payload
      try {
        payload = JSON.parse(payloadText)
      } catch (err) {
        payload = payloadText // 兜底：非 JSON 负载按原文处理
      }

      if (pendingEvent) {
        onEvent && onEvent(pendingEvent, payload)
      } else if (typeof payload === 'string') {
        onToken && onToken(payload)
      }
    }
  }
}

/**
 * 从非 SSE 响应里尽量还原出可读的错误原因
 */
async function readErrorMessage(response) {
  let text = ''
  try {
    text = await response.text()
  } catch (err) {
    // 响应体读不出来就只能报状态码
  }
  try {
    const parsed = JSON.parse(text)
    if (parsed && parsed.message) {
      return parsed.message
    }
  } catch (err) {
    // 非 JSON，按原文处理
  }
  if (text.trim()) {
    return text.trim().slice(0, 200)
  }
  return `服务异常（HTTP ${response.status}）`
}
