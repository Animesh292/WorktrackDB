# WorkTrack API: guide for the frontend

The exact contract is `src/main/resources/static/openapi.json`, served at `GET /api-docs` and readable at `/swagger-ui.html`. The tests keep it equal to the application, so types can be generated from it. This guide explains what a contract cannot.

## Connection

- Local address: `http://localhost:8080`. Keep it in one setting of the frontend.
- The backend must allow the frontend's origin: `WORKTRACK_CORS_ORIGINS=http://localhost:5173,https://<frontend address>`, exact and without a trailing slash.
- Send JSON, and the token as `Authorization: Bearer <token>`. There are no cookies.

## Signing in

1. `POST /login` with `{ "work_email", "password" }` returns `{ role, mustChangePassword, token }`.
2. If `mustChangePassword` is true, show only the password form. Every other request gives 403 `PASSWORD_CHANGE_REQUIRED`.
3. `POST /login/change-password` with `{ currentPassword, newPassword }` (12 to 128 characters) returns 204 and ends **every** token of the account, also the current one. Sign in again with the new password.
4. A token lasts 2 hours. There is no refresh and no logout on the server: to sign out, delete the token.

`GET /me` returns the signed-in person: `empId`, `role`, `firstName`, `lastName` and `departments`. Call it after signing in and after a page reload. The names can be null for the first Super-Admin.

Public routes: `POST /login`, `POST /register`, `GET /register/{uuid}`, `GET /workspaces/active`, `GET /workspace/{id}/departments`.

## Errors

Every error has the same body. Decide by `code`, show `message`.

```json
{ "timestamp": "2027-01-01T10:00:00Z", "status": 400, "code": "VALIDATION_FAILED",
  "message": "Request validation failed", "path": "/projects", "fieldErrors": { "name": "..." } }
```

| Status | What to do |
|--------|------------|
| 400 | Show `fieldErrors` beside the fields, otherwise `message` |
| 401 | `INVALID_CREDENTIALS` on the login page: wrong email or password. `INVALID_CREDENTIALS` on the password form: wrong current password. Any other code: delete the token and go to the login page |
| 403 | `PASSWORD_CHANGE_REQUIRED`: password form. Otherwise: no permission. Keep the user signed in |
| 404 | It does not exist |
| 409 | The state has changed. Load again and show `message`. `PROJECT_CLOSED`: switch to read-only. `CONCURRENT_UPDATE`: try once more |
| 422 | This step is not allowed from the current status |
| 429 | Wait the seconds in the `Retry-After` header |

## Lists

`?page=0&size=20&sort=createdAt,desc`. Pages start at 0. The entries are in `content`, with `totalElements`, `totalPages`, `number`, `first` and `last`. An unknown sort field gives 400.

## Dates

- Dates are `YYYY-MM-DD`.
- `createdAt`, `updatedAt` and the history's `timestamp` have no time zone: they are the local time of the server. Run the server in UTC (`-Duser.timezone=UTC`) and treat them as UTC.
- Only the `timestamp` of an error ends in `Z`.
- The audit log is shown in Indian time (`Asia/Kolkata`) to everyone, with seconds. Its `from` and `before` are UTC like all other times.

## Roles

| Role | Start page |
|------|------------|
| `Super-Admin`, `Admin` | `GET /portfolio/summary` and `/portfolio/projects`, for everything they see or for one department, `GET /audit-log`, and the lists of `/dashboards/...` |
| `Staff` | `GET /dashboards/staff` and its lists, and the three routes above for the own projects |

The `workspaceId` and `deptId` of an Admin come from `departments` in `GET /me`. Somebody else's department gives 403.

A Super-Admin manages workspaces with `/admin/workspaces`. A new workspace needs a department and then a first Admin (`POST /admin/workspaces/{id}/departments/{deptId}/first-admin`) before anybody can be approved there. Show `password` from the answer once; it cannot be read again.

Inside a project never decide by the system role. `GET /projects/{id}/members/me/permissions` returns what the caller may do there:

| Show | If |
|------|----|
| Edit project | `UPDATE_PROJECT_METADATA` |
| Complete or cancel project | `canChangeProjectStatus` |
| Add, change and remove members | `MANAGE_MEMBERS`. Role OWNER and the transfer: `canManageOwners` |
| New work item | `CREATE_WORK_ITEMS` |
| Edit or move an item | `UPDATE_ANY_WORK_ITEMS`, or `UPDATE_OWN_WORK_ITEMS` and the item is assigned to the caller |
| Assign | `ASSIGN_WORK_ITEMS` |
| Complete or reopen an item | `REVIEW_WORK` |
| Arrange items by dragging (`PUT .../work-items/{itemId}/place`) | `MANAGE_BACKLOG` |
| Plan, start and close sprints | `MANAGE_SPRINTS` |
| Nothing that changes anything | `readOnly` is true, because the project is completed or cancelled |

This only decides what to show. The server checks every request again.

## Status steps

Work items:

| From | To |
|------|----|
| `BACKLOG` | `READY`, `IN_PROGRESS`, `CANCELLED` |
| `READY` | `IN_PROGRESS`, `BACKLOG`, `CANCELLED` |
| `IN_PROGRESS` | `IN_REVIEW`, `BLOCKED`, `COMPLETED`, `BACKLOG`, `CANCELLED` |
| `IN_REVIEW` | `IN_PROGRESS`, `COMPLETED`, `BLOCKED`, `CANCELLED` |
| `BLOCKED` | `IN_PROGRESS`, `READY`, `CANCELLED` |
| `COMPLETED` | `IN_PROGRESS`, `CANCELLED` |
| `CANCELLED` | `BACKLOG` |

Projects: `DRAFT` to `ACTIVE` or `CANCELLED`, `ACTIVE` to `COMPLETED`, `RETIRED` or `CANCELLED`, `RETIRED` to `ACTIVE` or `CANCELLED`. An active sprint must be closed first. Only `RETIRED` can be taken back. Projects are never deleted.

A project also rests while its department is not `Active`: `GET /projects/{id}/members/me/permissions` then has `readOnly` and `departmentInactive`, and every change gives 409, except retiring and cancelling.

Sprints: `PLANNED` to `ACTIVE` or `CANCELLED`, `ACTIVE` to `COMPLETED` or `CANCELLED`. One active sprint per project.

## Audit log and rollback

`GET /audit-log` returns for each entry who, what, the project or department, the IP address (null for Staff and for old entries) and `rollback.state`:

| State | Show |
|-------|------|
| `POSSIBLE` | A button, and the time that is left until `until` |
| `LOCKED` | Older than 24 hours |
| `DONE` | `doneByEmpId` and `doneAt` |
| `NOT_SUPPORTED` | This kind of action cannot be undone |
| `NOT_ALLOWED` | Somebody else may do it |

`POST /audit-log/{entryId}/rollback` answers 204. 409 `ROLLBACK_NOT_POSSIBLE` says why not, usually because the same thing was changed again. Load everything again afterwards. An entry with `rollbackOf` is itself a rollback. Entries about departments and people have no `projectId`.

## Board and project keys

- The order of a project's items is changed with `PUT /projects/{id}/work-items/{itemId}/place` and either `{ "beforeItemId": 5 }` or `{ "afterItemId": 5 }`. Status and sprint are changed by their own requests.
- `GET /projects/{id}/work-items` takes `open=true` (not completed or cancelled) and `unplanned=true` (in no sprint).
- Ask `GET /projects/key-check` before a project is created. Somebody else can still take the key in between, so handle 409 as well.

## Things that surprise

- Some names are misspelled or capitalized in the API and must be used like this: `departmantName`, `worspaceId` (`GET /workspace/{id}/departments`), `RegistrationUUID`, `Status` (`GET /register/{uuid}`).
- The registration sends `workspaceId` and `departmentId`. `workspace` and `department` are ignored.
- Null in `PUT .../work-items/{id}` means "leave unchanged". To empty a field, name it in `clear`: `{ "clear": ["dueDate"] }`.
- The assignee is removed with `PATCH .../assignee` and `{ "assigneeEmpId": null }`.
- Approving a registration returns the temporary password once. Show it to the Admin immediately, it cannot be read again.
- `inProjectDepartment: false` in `GET /projects/{id}/members` marks somebody who manages the project and cannot be given work, such as a Super-Admin who created it. Do not offer them as assignee. `GET /projects/{id}/members/candidates` lists who can still be added.
- Most answers name people by employee id only. `GET /projects/{projectId}/members/people` returns the names for all ids that appear in a project. The employee list of a department, the department overview and applications contain names. A name can be null.
- `GET /projects/{id}/sprints/active` and `/members/me` give 404 when there is none. That is normal, not an error to show.
- Nothing is pushed. Ask `GET /notifications/unread-count` from time to time, for example every 60 seconds while the page is visible.
- A notification's `link` is a path such as `/projects/1/work-items/2`. Use the same paths in the frontend.
- Files cannot be attached.
