import { useSearchParams } from 'react-router'

/** The open dialog is part of the address, such as ?open=assign:5, so that the guide and other pages can lead straight to it. */
export function useOpen() {
  const [params, setParams] = useSearchParams()
  const [kind = '', id = ''] = (params.get('open') ?? '').split(':')
  const change = (value: string | null) => setParams((old) => {
    const next = new URLSearchParams(old)
    if (value) next.set('open', value)
    else next.delete('open')
    return next
  }, { replace: true })
  return { kind, id: Number(id) || undefined, open: (value: string) => change(value), close: () => change(null) }
}
