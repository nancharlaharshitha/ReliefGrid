# Two-person workflow

## Team member 1 — Backend
- Own `backend/`
- Build domain entities, repositories, services and controllers
- Implement and test allocation logic
- Keep API contracts documented in `docs/API.md`

## Team member 2 — Frontend and deployment
- Own `frontend/`
- Build screens and connect API methods
- Test workflows against local backend
- Prepare deployment notes and AWS infrastructure

## Together
- Agree request/response contracts before parallel work
- Create GitHub issues for tasks
- Use feature branches and pull requests
- Review each other's changes
- Record real test results and actual AWS services used

Do not share AWS root credentials. Use individual identities with least-privilege access.
