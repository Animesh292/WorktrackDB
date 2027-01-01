import { spawn } from 'node:child_process'
import { randomBytes } from 'node:crypto'
import { mkdirSync, openSync, readdirSync } from 'node:fs'
import { setTimeout as wait } from 'node:timers/promises'
import mysql from 'mysql2/promise'
import { BACKEND, FRONTEND } from './addresses'

// BCrypt hash of TEMPORARY_PASSWORD in fixtures.ts. Exists only in the scratch database.
const HASH = '$2a$10$TJu./y40OxPijDt.3HbIru9ZjFy9Jq0D28wcxx1neS7ktwKGw9ega'

/**
 * Starts the packaged backend on a new scratch database and removes that database afterwards.
 * It only ever touches the database it has created itself: an existing name makes CREATE DATABASE fail.
 */
export default async function startBackend() {
  const server = process.env.WORKTRACK_E2E_MYSQL
  if (!server) throw new Error('Set WORKTRACK_E2E_MYSQL to a disposable MySQL server, such as mysql://root:secret@127.0.0.1:3306')
  const jar = readdirSync('../target').find((name) => /^Worktrack_backend-.*\.jar$/.test(name))
  if (!jar) throw new Error('Build the backend first: mvnw package')

  const url = new URL(server)
  const database = `worktrack_e2e_${randomBytes(6).toString('hex')}`
  const db = await mysql.createConnection({ uri: server, multipleStatements: true })
  await db.query(`CREATE DATABASE \`${database}\``)

  mkdirSync('test-results', { recursive: true })
  const log = openSync('test-results/backend.log', 'w')
  const app = spawn('java', ['-Duser.timezone=UTC', '-jar', `../target/${jar}`, '--server.port=18080'], {
    stdio: ['ignore', log, log],
    env: {
      ...process.env,
      WORKTRACK_DB_URL: `jdbc:mysql://${url.hostname}:${url.port || 3306}/${database}`,
      WORKTRACK_DB_USERNAME: decodeURIComponent(url.username),
      WORKTRACK_DB_PASSWORD: decodeURIComponent(url.password),
      WORKTRACK_JWT_SECRET: randomBytes(48).toString('base64'),
      WORKTRACK_CORS_ORIGINS: FRONTEND,
      WORKTRACK_FLYWAY_ENABLED: 'true',
      // All tests come from one address
      WORKTRACK_CLIENT_MAX_LOGINS: '1000',
      WORKTRACK_CLIENT_MAX_REGISTRATIONS: '1000',
    },
  })
  const stopped = new Promise<void>((resolve) => app.once('exit', () => resolve()))

  async function stop() {
    app.kill()
    await stopped
    await db.query(`DROP DATABASE \`${database}\``)
    await db.end()
  }

  try {
    await untilHealthy(() => app.exitCode !== null)
    await db.query(`USE \`${database}\``)
    await db.query(SEED)
  } catch (error) {
    await stop()
    throw error
  }
  return stop
}

async function untilHealthy(hasExited: () => boolean) {
  for (let i = 0; i < 120; i++) {
    if (hasExited()) break
    const response = await fetch(`${BACKEND}/workspaces/active`).catch(() => null)
    if (response?.ok) return
    await wait(1000)
  }
  throw new Error('The backend did not start. See test-results/backend.log')
}

function person(id: number, first: string, last: string, role: string, workspace: number, mustChange: boolean, dept = 'D1') {
  const email = `${first.toLowerCase()}@worktrack.test`
  return `
INSERT INTO registration (reg_id, first_name, last_name, work_email, workspace_id, department_id, role, sex, experience, application_status, registration_uuid)
  VALUES (${id}, '${first}', '${last}', '${email}', 1, '${dept}', '${role}', 'O', 3, 'Approved', UUID());
INSERT INTO employee (employee_id, emp_id, reg_id, role, employee_status) VALUES (${id}, 'EM00000${id}', ${id}, '${role}', 'Active');
INSERT INTO login (password_hash, employee_id, work_email, must_change_password) VALUES ('${HASH}', ${id}, '${email}', ${mustChange});
${workspace ? `INSERT INTO emp_workspace (emp_id, work_id, dept_id) VALUES ('EM00000${id}', ${workspace}, '${dept}');` : ''}`
}

const SEED = `
INSERT INTO workspace (w_id, workspace_name, status) VALUES (1, 'Bengaluru', 'Active'), (2, 'Pune', 'Active');
INSERT INTO department (dept_id, w_id, dept_name, capacity, status) VALUES
  ('D1', 1, 'Engineering', 100, 'Active'), ('D2', 1, 'Operations', 100, 'Active'), ('D3', 1, 'Design', 100, 'Active'), ('D1', 2, 'Support', 100, 'Active');
${person(1, 'Asha', 'Rao', 'Super-Admin', 0, false)}
${person(2, 'Kiran', 'Shah', 'Admin', 1, false)}
${person(3, 'Noor', 'Khan', 'Staff', 1, true)}
${person(4, 'Ravi', 'Iyer', 'Staff', 1, false)}
${person(5, 'Mira', 'Bose', 'Admin', 1, false, 'D3')}
${person(6, 'Leo', 'Paul', 'Staff', 1, false, 'D3')}
INSERT INTO permanent_super_admin (employee_id) VALUES (1);
UPDATE department SET dept_head_employee_id = 2 WHERE dept_id = 'D1' AND w_id = 1;
`
