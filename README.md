# Grocery Delivery Site

Software Engineering Semester Project · Fall 2026 · Topic 14 · Scrum

The product goal is to let a local grocery store offer a small catalogue and let customers place or cancel simulated delivery orders without overselling inventory or delivery slots.

[Version 1.0.0](https://github.com/uzunbugra/grocery-delivery-site/releases/tag/v1.0.0) offers a 100-product catalogue, cart validation, delivery slot selection, checkout with simulated payment, order history and cancellation. Customers sign in with demo accounts. Stock, slot usage and orders are stored in SQLite. Use made-up customer data only.

- [Scrum plan, sprint goals and evidence index](docs/SCRUM.md)
- [Catalogue API, seed data and reset](docs/CATALOGUE.md)
- [Demo accounts and customer session API](docs/SESSIONS.md)
- [NFR-01 load test](docs/NFR01_LOAD_TEST.md)
- [Product Backlog](https://github.com/users/uzunbugra/projects/2/views/1)
- [Sprint Board](https://github.com/users/uzunbugra/projects/2/views/2)
- [Sprint milestones](https://github.com/uzunbugra/grocery-delivery-site/milestones)
- [CI/CD runs](https://github.com/uzunbugra/grocery-delivery-site/actions)

## 1. Set up your machine

1. Sign in to GitHub with the account invited to the team. If the repository opens with a 404, check that you have accepted the [repository invitation](https://github.com/uzunbugra/grocery-delivery-site/invitations).
2. Install Git and Docker. On macOS and Windows, open Docker Desktop and wait for the engine to start. On Linux, start your Docker Engine or Docker Desktop. Use Terminal on macOS or Linux and Git Bash on Windows for the commands in this guide. [Git installation](https://git-scm.com/install/) · [Docker installation](https://docs.docker.com/get-docker/)
3. Run these checks in your terminal. `docker version` should show both **Client** and **Server**. The last command downloads and runs a small test image.

   ```bash
   git --version
   docker version
   docker run --rm hello-world
   ```

4. Clone the repository and enter its directory. If Git asks you to sign in, use the GitHub account that accepted the invitation. One option for HTTPS access is to run `gh auth login` with an installed GitHub CLI, select **HTTPS**, and then run `gh auth setup-git` before retrying the clone. [GitHub CLI](https://cli.github.com/)

   ```bash
   git clone https://github.com/uzunbugra/grocery-delivery-site.git
   cd grocery-delivery-site
   git status --short --branch
   ```

If Git asks for your identity when you make your first commit, set it for this repository. Replace the example values with your name and a verified GitHub email or your GitHub-provided noreply address.

```bash
git config --local user.name "Your Name"
git config --local user.email "your-email@example.com"
```

Docker provides Java and Maven when it builds the application. Install **Java 21, Maven 3.9 and Node.js 24** separately if you want to build and run the backend and frontend checks directly on your machine.

## 2. Run the app in Docker

An **image** is the packaged application and runtime. A **container** is a running instance of that image. In this repository, the `Dockerfile` packages the Java service and the frontend homepage together.

Run these commands from the cloned project directory:

```bash
docker build -t grocery-delivery:local .
docker run -d --name grocery-local -p 127.0.0.1:8080:8080 grocery-delivery:local
docker ps --filter name=grocery-local
```

- `docker build` reads the `Dockerfile`. The final dot uses the current directory as the build context. The first build downloads base images and Maven dependencies and can take a few minutes.
- `docker run` starts the container in the background. The port mapping sends requests from your computer's port `8080` to the application's port `8080` in the container.
- Open [the homepage](http://127.0.0.1:8080/) in a browser. [The health endpoint](http://127.0.0.1:8080/health) should return `{"status":"ok"}`.

Run the same smoke test used by CI. It checks that both endpoints respond with the expected content.

```bash
bash scripts/smoke-test.sh
docker logs --tail 30 grocery-local
```

When you finish, stop and remove the container created in this section. The local image is still available for the next run.

```bash
docker stop grocery-local
docker rm grocery-local
```

After editing the source, build a new image and start a new container to see the changes. If the container exits unexpectedly, run `docker ps -a --filter name=grocery-local` and `docker logs grocery-local` before removing it.

### Keep data between containers

The app stores stock, delivery-slot usage and orders in a SQLite file at `/app/data/grocery.db` inside the container. See [ADR-0001](docs/adr/0001-persistence.md) for why SQLite was chosen. Without a named volume, the data is lost when you remove the container. To keep it, start the container with a named volume:

```bash
docker run -d --name grocery-local -p 127.0.0.1:8080:8080 \
  -v grocery-data:/app/data grocery-delivery:local
```

- **Reset to the seed data.** Stop and remove the container, run `docker volume rm grocery-data`, then start a new container.
- **Back up or restore.** Stop the container first, then copy the volume to or from a tar file:

  ```bash
  docker run --rm -v grocery-data:/data -v "$PWD":/backup alpine tar czf /backup/grocery-data.tgz -C /data .
  docker run --rm -v grocery-data:/data -v "$PWD":/backup alpine tar xzf /backup/grocery-data.tgz -C /data
  ```

- **Outside Docker.** `java -jar target/grocery-delivery.jar` uses `data/grocery.db` under the current directory. Set `DATABASE_PATH` to use another file, and delete the file to reset.

## 3. Run the checks locally

Check the installed versions first, then run the checks from the repository root.

```bash
java -version
mvn --version
node --version

mvn --batch-mode --no-transfer-progress clean verify
node --test frontend/tests/*.test.mjs
```

- Maven compiles the backend, runs JUnit tests, packages the app and generates the coverage report. Test results are in `target/surefire-reports/` and the JaCoCo report is at `target/site/jacoco/index.html`. The report covers the backend only.
- Node runs the frontend's automated checks and prints the result for each test. Tests live in `frontend/tests/`.
- The Docker build packages the application with Maven testing skipped inside the image build. Run the commands above or check the corresponding Actions jobs for automated test results.

After a successful Maven build, you can also start the app outside Docker using `java -jar target/grocery-delivery.jar`. Use Ctrl+C to stop it when you finish.

## 4. Open your first pull request

1. Open your assigned issue in the [Sprint Board](https://github.com/users/uzunbugra/projects/2/views/2). Read its acceptance criteria and move it to **In Progress** when you start.
2. Pull the latest `main` and create a branch named for your issue. Replace the example branch name with your own.

   ```bash
   git switch main
   git pull --ff-only
   git switch -c feat/gds-04-catalogue
   ```

3. Make the change and run the relevant tests. For a business rule, record the test-first failure and the passing result in the issue as described in the [Scrum plan](docs/SCRUM.md).
4. Review `git status` and `git diff`. Stage only your changed files. Replace the sample path, commit message and branch below with yours.

   ```bash
   git add -- path/to/your/changed-file
   git diff --staged
   git commit -m "GDS-04 Describe the change"
   git push -u origin feat/gds-04-catalogue
   ```

5. In GitHub, open **Pull requests → New pull request**. Select `main` as the base and your branch as the comparison branch. Fill in the PR template with the acceptance criteria, tests and evidence. Add a line such as `Closes #4` when merging will complete that issue.
6. When the PR is ready, request a peer review and move the issue to **In Review**. Wait for **Backend build and tests**, **Frontend tests** and at least one peer approval. Resolve review threads. After review, only `@uzunbugra` can merge into `main`. The owner can bypass the rules for maintenance and records any emergency bypass on the linked issue. [Main ruleset](https://github.com/uzunbugra/grocery-delivery-site/rules/27728598)

To address review feedback, commit the fix on the same branch and run `git push`. The existing PR updates automatically and Actions checks the new commit.

## 5. Read and troubleshoot CI/CD

**CI**, or continuous integration, checks the code in GitHub Actions whenever you push a branch or open or update a PR targeting `main`. The jobs run on a GitHub-hosted runner, an isolated machine set up for that workflow. An open PR can show both a branch-push run and a PR run for the same commit.

**CD** packages and deploys the application for testing. On a successful `main` run, **Package and deploy to test** builds a Docker image tagged with the full Git commit SHA, starts a container, runs the smoke test and publishes the image as a downloadable **artifact**. When a merge changes only documents, the image is still built and tested but not stored. The runner stops the container at the end of the run. The deployment job is normally **Skipped** on feature branches and PRs.

If a required check fails:

1. Open your PR's **Checks** tab or go to [Actions](https://github.com/uzunbugra/grocery-delivery-site/actions) and select the run for your branch and latest commit.
2. Open the failed job and expand its first failed step. Look for the failing test name, expected and actual output, or the first build error. On the run summary, download `backend-reports` or `frontend-report` when available. [GitHub workflow log guide](https://docs.github.com/en/actions/how-tos/monitor-workflows/use-workflow-run-logs)
3. Reproduce the error locally with the matching command in [Run the checks locally](#3-run-the-checks-locally). Fix the cause, rerun the checks, commit and push to the same branch.
4. Check the new run before asking for another review. If the failure was temporary infrastructure trouble, link the failed run in the issue and rerun the failed job once GitHub or the external service is available.

The [workflow file](.github/workflows/ci-cd.yml) defines the triggers, jobs and exact commands.

## 6. Run the image published by CI

Use this when you want to verify the same image GitHub Actions tested or when you are collecting delivery evidence. To get the image, choose a successful `main` run in **Actions**, confirm that **Package and deploy to test** passed and download `grocery-delivery-<SHA>` from **Artifacts**. Extract the ZIP to get `grocery-delivery-image.tar.gz`. The suffix in the artifact name is the full commit SHA.

Images are kept for 7 days and test reports for 30 days, because artifact storage is limited. If a `main` revision has no image, select **Run workflow** on the `main` branch in **Actions**. This always publishes an image of the latest `main` revision. To keep a release image for longer, attach the downloaded `grocery-delivery-image.tar.gz` to its GitHub release.

From the repository root, the [first successful deployment](https://github.com/uzunbugra/grocery-delivery-site/actions/runs/44746703549) shows the format. You can also download an image with the GitHub CLI. Use `gh auth status` to check that it is signed in. The image of that example run is no longer stored, so replace both the run ID and the SHA with values from a recent run.

```bash
run_id=44746703549
release_sha=9592ce2a7a3c4a9a28387126b9d09ebdc892f559
artifact_dir=$(mktemp -d)

gh run download "$run_id" --repo uzunbugra/grocery-delivery-site \
  --name "grocery-delivery-$release_sha" --dir "$artifact_dir"
docker load -i "$artifact_dir/grocery-delivery-image.tar.gz"
```

If you downloaded through the browser, replace the example SHA and file path below. Keep the quotes around the path if it contains spaces. The archive is read directly by `docker load`.

```bash
release_sha=9592ce2a7a3c4a9a28387126b9d09ebdc892f559
docker load -i "/path/to/extracted/grocery-delivery-image.tar.gz"
```

The GitHub runner builds for Linux AMD64, so ARM systems need AMD64 emulation.

Stop any existing container using host port `8080` before starting this one. The output of the first command should match `release_sha`.

```bash
docker image inspect --format '{{index .Config.Labels "org.opencontainers.image.revision"}}' \
  "grocery-delivery:$release_sha"
docker run -d --name grocery-release --platform linux/amd64 \
  -p 127.0.0.1:8080:8080 "grocery-delivery:$release_sha"
bash scripts/smoke-test.sh
docker logs --tail 30 grocery-release
docker stop grocery-release
docker rm grocery-release
```

To rehearse a rollback, record the current run and SHA, stop the current container, then repeat these steps with a previous verified run and SHA. Confirm the homepage and health check after the switch and record the result in the delivery issue. Verify that the old version can read the current data or follow the documented recovery procedure before rolling back. Retain the assessed image and its source revision with the final project evidence.

## Common problems

| What you see | What to check |
| --- | --- |
| Repository or board returns 404 | Sign in with the invited account and accept the repo invitation. |
| `Cannot connect to the Docker daemon` | Start Docker Desktop or Docker Engine, then rerun `docker version` and look for **Server**. |
| Port `8080` is already allocated | Find the existing container with `docker ps`. Stop it if it is yours, or use `-p 127.0.0.1:8081:8080` and run `bash scripts/smoke-test.sh http://127.0.0.1:8081`. |
| Container name already in use | Run `docker ps -a --filter name=grocery-local`. Reuse the running container or stop and remove the old project container before starting a replacement. |
| Java reports the wrong version | Run `mvn --version` to check which JDK Maven actually uses. Point `JAVA_HOME` at Java 21 and try again. |
| PR checks pass but merge is blocked | Check for a missing peer approval, unresolved review threads or a branch that needs updating. The repo owner handles the merge. |
| The run has reports but no Docker image | Use a `main` run with a successful **Package and deploy to test** job. |

## What to include when asking for help

Include the issue number, operating system and terminal, current branch, the exact command you ran, the first relevant error and what you tried. For CI, add the run link and failed step name when asking someone with repository access. Use the same details if asking an AI assistant. Remove tokens, passwords and other credentials from any pasted output.
