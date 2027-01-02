# Security Policy

## Supported Versions

Security fixes are provided for the latest published stable release only. The current supported release is listed below; older releases should be upgraded.

| Version | Supported |
| --- | --- |
| 1.8.3 | Yes |
| Older versions | No |

## Reporting a Vulnerability

Please report suspected vulnerabilities privately through [GitHub's private vulnerability reporting](https://github.com/tobecrazy/Aircraft/security/advisories/new). Do not open a public issue or pull request containing exploit details. If private reporting is unavailable, contact the repository owner through [GitHub](https://github.com/tobecrazy) and ask for a private reporting channel.

Include the affected version or commit, Android version and device details where relevant, steps to reproduce, the security impact, and any safe proof of concept. Please avoid sending real payment-card details, contact data, credentials, or other personal information; use synthetic data instead. Do not include secrets or live exploit payloads in public comments.

The maintainer will acknowledge a report within seven days and provide a status update within 30 days. Reports will be assessed for impact and reproducibility. If accepted, the issue will be fixed in a supported release and credited with the reporter's consent. If declined, the reporter will receive an explanation. These targets are response goals, not a guarantee of a release date.

Please allow time for a fix and coordinated disclosure before sharing details publicly. This project includes Android app and library modules; vulnerabilities in third-party dependencies or services should also be reported to their respective maintainers.

## Security-Sensitive Areas

Aircraft handles data on the device, including game progress, contact-provider data in developer tools, document and image content selected by the user, NFC tag contents, and payment-card number and expiry read by the NFC and camera card tools. Card details and OCR text must not be included in logs, persisted, or uploaded. Reports involving these data flows should identify the affected feature without including actual sensitive data.
