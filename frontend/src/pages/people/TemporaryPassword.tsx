import { Dialog } from '../../components/ui'

/** The password exists only in this answer, so the dialog does not close with Escape. */
export function TemporaryPassword({ title, children, empId, workEmail, password, onClose }: { title: string; children: React.ReactNode; empId?: string; workEmail?: string; password?: string; onClose: () => void }) {
  return (
    <Dialog title={title}>
      <p>{children}</p>
      <dl className="details">
        <dt>Employee id</dt><dd>{empId}</dd>
        <dt>Work email</dt><dd>{workEmail}</dd>
        <dt>Temporary password</dt><dd className="code" data-testid="temporary-password">{password}</dd>
      </dl>
      <div className="actions"><button type="button" onClick={onClose}>I have noted the password</button></div>
    </Dialog>
  )
}
