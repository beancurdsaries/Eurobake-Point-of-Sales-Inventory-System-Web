# How the work is run

The web version is organised as a Scrum backlog in four two-week, sprint-sized increments. These files are the working artefacts:

- [Product backlog](backlog.md): epics and user stories with acceptance criteria and estimates.
- [Sprint plan](sprints.md): sprint goals, the stories in each, review demos and risks.
- [Definition of Done](definition-of-done.md): what "done" means for every story, checked in each pull request.

New stories go in as GitHub issues with the **User story** template. Each pull request links its story and ticks the Definition of Done in the [pull request template](../../.github/pull_request_template.md), and CI must be green before merge.

## Roles

| Role | Responsibility |
| --- | --- |
| Product owner | The bakery owner's voice: orders the backlog and accepts stories at the sprint review |
| Scrum master | Keeps the ceremonies short and removes blockers |
| Development team | Designs, builds, tests and deploys; owns the estimates |

## Ceremonies

| Event | When | Length |
| --- | --- | --- |
| Sprint planning | First Monday of the sprint | 2 hours |
| Daily stand-up | Every working day, 9:15 | 15 minutes |
| Backlog refinement | Second Wednesday | 1 hour |
| Sprint review with a demo on the demo data | Last Friday | 1 hour |
| Retrospective | Last Friday, after the review | 45 minutes |
