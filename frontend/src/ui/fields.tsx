import { useRef, useState } from 'react'
import type { InputHTMLAttributes, ReactNode } from 'react'
import { byteSize } from '../format'
import { useAction } from '../hooks'
import { IconButton, Issue } from './common'
import { Icon } from './Icon'

export function FormBody({ busy, children }: { busy: boolean; children: ReactNode }) {
  return <div className="dialog-content"><fieldset className="stack" disabled={busy}>{children}</fieldset></div>
}

export function Password(props: InputHTMLAttributes<HTMLInputElement>) {
  const [show, setShow] = useState(false)
  return <span className="password">
    <input required maxLength={72} {...props} type={show ? 'text' : 'password'} />
    <IconButton icon={show ? 'hidden' : 'eye'} label={show ? 'Скрыть пароль' : 'Показать пароль'}
      onClick={() => setShow(!show)} />
  </span>
}

export function CancelEdit({ busy, discard, close }: { busy: boolean; discard: () => void; close: () => void }) {
  return <button type="button" disabled={busy} onClick={() => { discard(); close() }}>Отмена</button>
}

export function DraftNotice({ draft }: {
  draft: { restored: boolean; discard: () => void; volatile: boolean }
}) {
  if (!draft.restored && !draft.volatile) return null
  return <div className="notice" role="status">
    {draft.volatile ? 'Черновик доступен до перезагрузки страницы.' : 'Восстановлен черновик из этой вкладки.'}
    <button className="link" type="button" onClick={draft.discard}>Сбросить черновик</button>
  </div>
}

export function LocationInput({ value, change }: { value: string; change: (text: string) => void }) {
  const gps = useAction()
  function locate() {
    if (!navigator.geolocation) throw new Error('В этом браузере нет доступа к GPS. Впишите координаты вручную.')
    return new Promise<void>((resolve, reject) => {
      navigator.geolocation.getCurrentPosition(({ coords }) => {
        change(coords.latitude.toFixed(6) + ', ' + coords.longitude.toFixed(6))
        resolve()
      }, () => reject(new Error('Не удалось определить место. Проверьте разрешение на геолокацию или укажите координаты вручную.')),
      { enableHighAccuracy: true, timeout: 10000 })
    })
  }
  return <div className="field">
    <label>Широта, долгота
      <input placeholder="51.5074, -0.1278" value={value}
        onChange={event => { change(event.target.value); gps.clear() }} />
    </label>
    <button type="button" className="link" disabled={gps.busy} onClick={() => gps.run(locate)}>
      <Icon name="pin" />{gps.busy ? 'Определяем место…' : 'Взять координаты устройства'}
    </button>
    <Issue error={gps.error} />
  </div>
}

const maxFile = 50 * 1024 * 1024

export function FilePicker({ draft, progress }: {
  draft: { files: File[]; changeFiles: (files: File[]) => void; missing: string[]; forgetMissing: () => void }
  progress?: number
}) {
  const input = useRef<HTMLInputElement>(null)
  const camera = useRef<HTMLInputElement>(null)
  const [error, setError] = useState<Error>()
  const { files, changeFiles, missing } = draft

  function collect(field: HTMLInputElement) {
    const list = [...files, ...Array.from(field.files || [])]
    field.value = ''
    const bad = list.find(f => !f.size || f.size > maxFile || !/\.(jpe?g|png|webp|pdf|docx|txt)$/i.test(f.name))
    if (bad) {
      const cause = !bad.size ? 'файл пуст' : bad.size > maxFile ? 'размер превышает 50 МБ' : 'формат не поддерживается'
      setError(new Error(bad.name + ' — ' + cause))
    } else if (list.length > 5) {
      setError(new Error('За один раз можно отправить до пяти файлов.'))
    } else {
      setError(undefined)
      changeFiles(list)
    }
  }

  return <div className="field">
    <div className="actions">
      <input hidden ref={input} type="file" accept=".jpeg,.jpg,.png,.webp,.pdf,.docx,.txt" multiple
        onChange={event => collect(event.currentTarget)} />
      <input hidden ref={camera} type="file" accept="image/*" capture="environment"
        onChange={event => collect(event.currentTarget)} />
      <button type="button" onClick={() => input.current?.click()}><Icon name="clip" />Прикрепить</button>
      <button type="button" className="camera" onClick={() => camera.current?.click()}><Icon name="camera" />Камера</button>
    </div>
    <small>До 5 файлов по 50 МБ. JPG, PNG, WebP, PDF, DOCX или TXT.</small>
    <Issue error={error} />
    {missing.length > 0 && <div className="notice caution">
      Добавьте файлы повторно — {missing.join(', ')}
      <button className="link" type="button" onClick={draft.forgetMissing}>Продолжить без них</button>
    </div>}
    {files.map((file, i) => <div key={i} className="file"><span>{file.name}</span><small>{byteSize(file.size)}</small>
      <IconButton label={'Убрать ' + file.name} icon="close"
        onClick={() => { changeFiles(files.filter((_, n) => n !== i)); setError(undefined) }} />
    </div>)}
    {progress != null && files.length > 0 && <div role="status" className="upload">
      <progress aria-label="Отправка файлов" value={progress} max="100" />
      {progress < 100 ? progress + '%' : 'Проверяем файлы…'}
    </div>}
  </div>
}
