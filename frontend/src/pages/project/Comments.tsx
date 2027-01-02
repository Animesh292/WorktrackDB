import { useRef, useState, type FormEvent } from 'react'
import { useQuery } from '@tanstack/react-query'
import { api, data } from '../../api/client'
import type { components } from '../../api/schema'
import { useMe } from '../../auth/useMe'
import { Avatar } from '../../components/Person'
import { Dialog, ErrorNote, Loading, TextField } from '../../components/ui'
import { useNames, type Names } from '../../work/names'
import { useChange, useProject } from '../../work/project'
import { parseTime, timeAgo } from '../../work/time'

type Comment = components['schemas']['CommentResponseDTO']
const PAGE = 100
const MOST_PAGES = 10

export function Comments({ itemId }: { itemId: number }) {
  const { projectId, can } = useProject()
  const me = useMe().data
  const names = useNames(projectId)
  const form = useRef<HTMLFormElement>(null)
  const [text, setText] = useState('')
  const [editing, setEditing] = useState<Comment | null>(null)
  const [removing, setRemoving] = useState<Comment | null>(null)
  const path = { projectId, itemId }
  const comments = useQuery({
    queryKey: ['work', projectId, 'comments', itemId],
    // Oldest first, as the API sends them. A discussion is read as a whole, so all pages are loaded.
    queryFn: async () => {
      const all: Comment[] = []
      for (let page = 0; page < MOST_PAGES; page++) {
        const result = await data(api.GET('/projects/{projectId}/work-items/{itemId}/comments', { params: { path, query: { page, size: PAGE } } }))
        all.push(...(result.content ?? []))
        if (result.last !== false) return { all, more: false }
      }
      return { all, more: true }
    },
  })
  const add = useChange(() => data(api.POST('/projects/{projectId}/work-items/{itemId}/comments', { params: { path }, body: { content: text.trim() } })), () => setText(''))
  const remove = useChange((commentId: number) => api.DELETE('/projects/{projectId}/work-items/{itemId}/comments/{commentId}', { params: { path: { ...path, commentId } } }), () => setRemoving(null))
  const mention = (empId: string) => {
    setText((old) => `${old}${old && !/\s$/.test(old) ? ' ' : ''}@${empId} `)
    form.current?.querySelector('textarea')?.focus()
  }
  const submit = (event: FormEvent) => { event.preventDefault(); if (text.trim()) add.mutate(undefined) }

  return (
    <section aria-labelledby="comments">
      <h2 id="comments">Comments</h2>
      <ErrorNote error={comments.error} onRetry={() => void comments.refetch()} />
      {comments.isPending && <Loading />}
      {comments.data?.all.length === 0 && <p className="hint">Nobody has commented yet.</p>}
      <ul className="comments" aria-label="Comments">
        {comments.data?.all.map((comment) => {
          const mine = comment.authorEmpId === me?.empId
          return (
            <li key={comment.id}>
              <Avatar name={names.of(comment.authorEmpId)} />
              <div className="comment-body">
              <p className="comment-head">
                <strong>{names.of(comment.authorEmpId)}{mine && ' (you)'}</strong>{' '}
                {comment.createdAt && <time dateTime={parseTime(comment.createdAt).toISOString()}>{timeAgo(comment.createdAt)}</time>}{comment.isEdited && ', edited'}
              </p>
              <p className="prose">{mentions(comment.content ?? '', names)}</p>
              {can('COMMENT') && (mine || can('MANAGE_MEMBERS')) && (
                <div className="comment-actions">
                  {mine && <button type="button" className="button-text" onClick={() => setEditing(comment)}>Edit comment</button>}
                  <button type="button" className="button-text" onClick={() => { remove.reset(); setRemoving(comment) }}>Delete comment</button>
                </div>
              )}
              </div>
            </li>
          )
        })}
      </ul>
      {comments.data?.more && <p className="hint">Only the first {PAGE * MOST_PAGES} comments are shown.</p>}
      {can('COMMENT') && (
        <form ref={form} onSubmit={submit}>
          <ErrorNote error={add.error} />
          <TextField label="Add a comment" maxLength={5000} required hint="To notify somebody, choose them below" value={text} onChange={(e) => setText(e.target.value)} />
          <Mention onChoose={mention} />
          <button type="submit" disabled={add.isPending || !text.trim()}>{add.isPending ? 'Sending…' : 'Comment'}</button>
        </form>
      )}
      {editing && <EditComment comment={editing} path={path} onClose={() => setEditing(null)} />}
      {removing && (
        <Dialog title="Delete this comment?" onClose={() => setRemoving(null)}>
          <ErrorNote error={remove.error} />
          <p>It cannot be restored. The history keeps that a comment was deleted, without its text.</p>
          <div className="actions">
            <button type="button" disabled={remove.isPending} onClick={() => remove.mutate(removing.id!)}>Delete</button>
            <button type="button" className="button-quiet" onClick={() => setRemoving(null)}>Keep it</button>
          </div>
        </Dialog>
      )}
    </section>
  )
}

function EditComment({ comment, path, onClose }: { comment: Comment; path: { projectId: number; itemId: number }; onClose: () => void }) {
  const [text, setText] = useState(comment.content ?? '')
  const save = useChange(() => data(api.PUT('/projects/{projectId}/work-items/{itemId}/comments/{commentId}', { params: { path: { ...path, commentId: comment.id! } }, body: { content: text.trim() } })), onClose)
  const submit = (event: FormEvent) => { event.preventDefault(); save.mutate(undefined) }
  return (
    <Dialog title="Edit your comment" onClose={onClose}>
      <form onSubmit={submit}>
        <ErrorNote error={save.error} />
        <TextField label="Comment" maxLength={5000} required value={text} onChange={(e) => setText(e.target.value)} />
        <div className="actions">
          <button type="submit" disabled={save.isPending || !text.trim()}>Save</button>
          <button type="button" className="button-quiet" onClick={onClose}>Cancel</button>
        </div>
      </form>
    </Dialog>
  )
}

/** The members by name, because the API needs their ids in the text. Loaded when opened. */
function Mention({ onChoose }: { onChoose: (empId: string) => void }) {
  const { projectId } = useProject()
  const names = useNames(projectId)
  const me = useMe().data
  const [open, setOpen] = useState(false)
  const members = useQuery({
    queryKey: ['project', projectId, 'members', 'all'],
    queryFn: () => data(api.GET('/projects/{projectId}/members', { params: { path: { projectId }, query: { size: 100 } } })),
    enabled: open,
  })
  const others = members.data?.content?.filter((m) => m.empId !== me?.empId)
  return (
    <details className="mention-list" open={open} onToggle={(e) => setOpen(e.currentTarget.open)}>
      <summary>Mention a member</summary>
      <ErrorNote error={members.error} />
      {others?.length === 0 && <p className="hint">This project has no other members.</p>}
      <div className="row-actions">
        {others?.map((m) => <button key={m.id} type="button" className="button-quiet" onClick={() => { setOpen(false); onChoose(m.empId!) }}>{names.of(m.empId)}</button>)}
      </div>
    </details>
  )
}

/** The text stays text. Only the mentions are set in bold, with the name instead of the id. */
function mentions(content: string, names: Names) {
  return content.split(/(@EM\d+)/i).map((part, i) => (i % 2 ? <strong key={i} className="mention">@{names.of(part.slice(1).toUpperCase())}</strong> : part))
}
