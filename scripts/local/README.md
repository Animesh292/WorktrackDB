# Run WorkTrack on a Windows PC

These files use a new database, `worktracklocal`. Databases you already have are not changed.

You need MySQL 8.0 on port 3306 with MySQL Workbench, JDK 17 or newer with `JAVA_HOME` set, Node.js 22.22 or newer, and Git.
Ports 8080 and 5173 must be free. Commands are for Command Prompt, in the project folder (the one with `mvnw.cmd`).

## The first time

1. **Get the code.** Nothing is merged into `main`, so pulling `main` is not enough.

   ```
   git fetch origin
   git switch review/local-setup
   ```

   If Git says that your local changes would be overwritten, nothing has changed. Leave them where they are, put the code
   in a second folder, and use that folder from here on:

   ```
   git worktree add ..\worktrack-local review/local-setup
   cd ..\worktrack-local
   ```

2. **Create the database.** In Workbench, connect to your local server as `root`. Choose File > Open SQL Script, open
   `scripts\local\1-create-database.sql`, and run the whole script (Ctrl+Shift+Enter). Copy the password in the last result.

3. **Start the backend.** Paste the password when it asks. The first start also downloads libraries.

   ```
   scripts\local\start-backend.cmd
   ```

   It is connected when you see `HikariPool-1 - Start completed` and then `Started WorktrackBackendApplication`.
   <http://localhost:8080/workspaces/active> then shows `[]`, which is an answer from the empty database.

4. **Add the first people.** Leave the backend running. In Workbench, open and run `scripts\local\2-first-people.sql`.
   The last result shows two accounts, and the address of step 3 now shows `Head office`.

5. **Start the frontend** in a second Command Prompt, in the same project folder:

   ```
   cd frontend
   npm ci
   npm run dev
   ```

6. **Sign in** at <http://localhost:5173>. Both accounts have the temporary password `WorkTrack-local-1` and choose their
   own at the first sign-in.

   | Account | Role |
   |---|---|
   | `superadmin@worktrack.local` | Super-Admin |
   | `admin@worktrack.local` | Admin, head of Engineering and Operations |

   Everyone else registers in the application. Under People, the Admin approves those who chose Engineering, and the
   Super-Admin approves anyone.

## Later

Run `scripts\local\start-backend.cmd`, and `npm run dev` in `frontend`. Ctrl+C stops each of them. After a restart of the
backend everyone signs in again.

## When it does not start

Maven can end with `BUILD SUCCESS` although the backend stopped, so look for the error above that line.

| Message | What to do |
|---|---|
| `Access denied for user 'worktracklocal'` | The password is wrong. The last lines of `1-create-database.sql` show how to choose a new one. |
| `Communications link failure` | MySQL is not running, or not on port 3306. Start the MySQL service, or change the port in `start-backend.cmd`. |
| `Port 8080 was already in use` | Stop the other program, often an earlier backend. |
| `JAVA_HOME` is missing or wrong | Set it to the folder of JDK 17 or newer and open a new Command Prompt. |
