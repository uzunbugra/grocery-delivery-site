# Grocery Delivery Site

Software Engineering Semester Project · Fall 2026 · Topic 14 · Scrum

The product goal is to let a local grocery store offer a small catalogue and let customers place or cancel simulated delivery orders without overselling inventory or delivery slots.

This repository currently contains the project setup, starter web service and automated checks. The first sprint adds the catalogue and cart validation.

- [Scrum plan, sprint goals and evidence index](docs/SCRUM.md)
- [Catalogue API, seed data and reset](docs/CATALOGUE.md)
- [Product Backlog](https://github.com/uzunbugra/grocery-delivery-site/issues?q=is%3Aissue+sort%3Acreated-asc)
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

Create a short-lived branch such as `feat/gds-04-catalogue` from `main`. Link the issue in the pull request, request a peer review and address the review with CI passing. Only `@uzunbugra` can update `main`, including merging pull requests. The owner can bypass the rules for repository maintenance. Use reviewed pull requests for normal integration and record any emergency bypass on the linked issue.

## Test delivery and recovery

GitHub Actions runs backend and frontend checks on branch pushes and pull requests to `main`. A successful `main` run builds a Docker image tagged with the commit SHA, deploys it in the runner's `test` environment, checks the homepage and health endpoint and uploads the tested image. The test container stops at the end of the run.

To reproduce a deployment, download the `grocery-delivery-<SHA>` artifact from a successful run and unzip the artifact to obtain `grocery-delivery-image.tar.gz`.

```sh
docker load -i grocery-delivery-image.tar.gz
docker run -d --name grocery-release -p 127.0.0.1:8080:8080 grocery-delivery:<SHA>
./scripts/smoke-test.sh
```

Substitute the commit SHA before running the command. GitHub builds a Linux AMD64 image. On an ARM workstation, include `--platform linux/amd64` if emulation is available. To roll back, remove the current container, load and start the previous verified SHA and repeat the smoke test. Check state and migration compatibility once persistence is added. Retain the assessed release artifact and exact revision as part of the final evidence.
