# Security policy

## Supported versions

Only the latest release receives security fixes. This project started as a final-year academic project and is maintained on a best-effort basis.

## Reporting a vulnerability

Please do not open a public issue, pull request or discussion for a security problem.

Report it privately through GitHub: open the **Security** tab of this repository and choose **Report a vulnerability**.

Include what you can of the following:

- the affected component (`app`, `backend`, `firebase`, `contracts`, `tools` or `.github`) and version or commit;
- the steps to reproduce the problem;
- the impact you expect;
- a suggested fix, if you have one.

Reports are answered on a best-effort basis, with no guaranteed response time. Once a fix is available, the report can be disclosed with credit to you, if you want it.

## Testing rules

Test only against your own local environment, using the Firebase Emulator Suite described in the app and backend READMEs.

Do not test against any deployed instance, do not access or change data that belongs to other people, and do not run automated scans or load tests against a running service. If you come across personal data by accident, stop, do not keep a copy, and mention it in your report.

## Out of scope

- Deployments of this code run by third parties: report those to whoever runs them.
- Vulnerabilities in third-party services, such as Firebase or Google Cloud: report those to the provider.
- Dependency updates with no demonstrated impact on this project.
