import { useState, type FormEvent } from 'react'
import { useQuery } from '@tanstack/react-query'
import { api, data } from '../../api/client'
import type { components } from '../../api/schema'
import { useMe } from '../../auth/useMe'
import { Dialog, ErrorNote, Loading, TextField } from '../../components/ui'
import { useChange, useProject } from '../../work/project'
import { parseTime, timeAgo } from '../../work/time'

type Comment = components['schemas']['CommentResponseDTO']
const PAGE = 100
const MOST_PAGES = 10

export function Comments({ itemId }: { itemId: number }) {
  const { projectId, can } = useProject()
  const me = useMe().data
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
              <p className="comment-head">
                <strong>{comment.authorEmpId}{mine && ' (you)'}</strong>{' '}
                {comment.createdAt && <time dateTime={parseTime(comment.createdAt).toISOString()}>{timeAgo(comment.createdAt)}</time>}{comment.isEdited && ', edited'}
              </p>
              <p className="prose">{mentions(comment.content ?? '')}</p>
              {can('COMMENT') && (mine || can('MANAGE_MEMBERS')) && (
                <div className="comment-actions">
                  {mine && <button type="button" className="button-text" onClick={() => setEditing(comment)}>Edit comment</button>}
                  <button type="button" className="button-text" onClick={() => { remove.reset(); setRemoving(comment) }}>Delete comment</button>
                </div>
              )}
            </li>
          )
        })}
      </ul>
      {comments.data?.more && <p className="hint">Only the first {PAGE * MOST_PAGES} comments are shown.</p>}
      {can('COMMENT') && (
        <form onSubmit={submit}>
          <ErrorNote error={add.error} />
          <TextField label="Add a comment" maxLength={5000} required hint="Write @ and an employee id, such as @EM000123, to notify someone" value={text} onChange={(e) => setText(e.target.value)} />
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

/** The text stays text. Only the mentions are set in bold. */
function mentions(content: string) {
  return content.split(/(@EM\d+)/i).map((part, i) => (i % 2 ? <strong key={i} className="mention">{part}</strong> : part))
}
