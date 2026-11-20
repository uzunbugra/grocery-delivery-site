# Grocery Delivery Site

Software Engineering Semester Project · Fall 2026 · Topic 14 · Scrum

The product goal is to let a local grocery store offer a small catalogue and let customers place or cancel simulated delivery orders without overselling inventory or delivery slots.

This repository currently contains the project setup, starter web service and automated checks. The first sprint adds the catalogue and cart validation.

- [Scrum plan, sprint goals and evidence index](docs/SCRUM.md)
- [Product Backlog](https://github.com/users/uzunbugra/projects/2/views/1)
- [Sprint Board](https://github.com/users/uzunbugra/projects/2/views/2)
- [Sprint milestones](https://github.com/uzunbugra/grocery-delivery-site/milestones)
- [CI/CD runs](https://github.com/uzunbugra/grocery-delivery-site/actions)

## Run the starter service

From the repository root with Docker running:

```sh
docker build -t grocery-delivery:local .
docker run --rm --name grocery-local -p 127.0.0.1:8080:8080 grocery-delivery:local
```

Open `http://127.0.0.1:8080/`. In a second terminal, run `./scripts/smoke-test.sh`. Stop the container with Ctrl+C.

For local development, use Java 21, Maven 3.9 and Node.js 24.

```sh
mvn --batch-mode clean verify
node --test frontend/tests/*.test.mjs
java -jar target/grocery-delivery.jar
```

JUnit output is written to `target/surefire-reports/` and the JaCoCo report to `target/site/jacoco/index.html`. The starter report covers the HTTP scaffold. Add business-rule coverage and report its scope as the MVP is implemented.

## Work through a pull request

Accept the repository invitation from the GitHub account invited to the team. Create a short-lived branch such as `feat/gds-04-catalogue` from `main` and open a pull request against `main`. Link the issue and move it to **In Review** when the change is ready.

Wait for **Backend build and tests**, **Frontend tests** and at least one peer approval. Resolve review threads before the owner merges. Only `@uzunbugra` can update `main`, including merging pull requests. The owner can bypass the [main ruleset](https://github.com/uzunbugra/grocery-delivery-site/rules/27728598) for repository maintenance. Record any emergency bypass on the linked issue.

## Test delivery and recovery

GitHub Actions runs backend and frontend checks on branch pushes and pull requests to `main`. A successful `main` run builds a Docker image tagged with the commit SHA, deploys it in the runner's `test` environment, checks the homepage and health endpoint and uploads the tested image. The test container stops at the end of the run.

To reproduce a deployment with an authenticated GitHub CLI, use the run ID and full source SHA shown in a successful `main` run. The values below refer to the first successful test deployment.

```sh
run_id=44746703549
release_sha=9592ce2a7a3c4a9a28387126b9d09ebdc892f559
artifact_dir=$(mktemp -d)

gh run download "$run_id" --repo uzunbugra/grocery-delivery-site \
  --name "grocery-delivery-$release_sha" --dir "$artifact_dir"
docker load -i "$artifact_dir/grocery-delivery-image.tar.gz"
docker run -d --name grocery-release --platform linux/amd64 \
  -p 127.0.0.1:8080:8080 "grocery-delivery:$release_sha"
./scripts/smoke-test.sh
docker stop grocery-release
docker rm grocery-release
```

The runner builds a Linux AMD64 image. An ARM workstation needs AMD64 emulation. You can also download the artifact ZIP from the run page and extract the image archive. For a rollback, stop and remove the current container, repeat the deployment with the previous verified run and SHA, and record the smoke-test result. Check state and migration compatibility once persistence is added. Retain the assessed release artifact and exact revision as part of the final evidence.
