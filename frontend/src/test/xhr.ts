import { vi } from 'vitest'

export interface FakeUpload {
  method: string
  url: string
  body: FormData | null
}

type Responder = (upload: FakeUpload) => { status: number; body: unknown }

/**
 * XMLHttpRequest mínimo para os testes de upload: informa progresso de 50% e 100% e
 * responde com o que o responder devolver.
 */
export function mockXhr(responder: Responder) {
  const uploads: FakeUpload[] = []

  class FakeXhr {
    status = 0
    responseText = ''
    upload: { onprogress: ((event: ProgressEvent) => void) | null } = { onprogress: null }
    onload: (() => void) | null = null
    onerror: (() => void) | null = null
    onabort: (() => void) | null = null
    private method = ''
    private url = ''
    private aborted = false

    open(method: string, url: string) {
      this.method = method
      this.url = url
    }

    setRequestHeader() {}

    abort() {
      this.aborted = true
      this.onabort?.()
    }

    send(body: FormData | null) {
      const upload = { method: this.method, url: this.url, body }
      uploads.push(upload)
      setTimeout(() => {
        if (this.aborted) return
        this.upload.onprogress?.({ lengthComputable: true, loaded: 50, total: 100 } as ProgressEvent)
        this.upload.onprogress?.({ lengthComputable: true, loaded: 100, total: 100 } as ProgressEvent)
        const result = responder(upload)
        this.status = result.status
        this.responseText = JSON.stringify(result.body)
        this.onload?.()
      }, 0)
    }
  }

  vi.stubGlobal('XMLHttpRequest', FakeXhr)
  return uploads
}
