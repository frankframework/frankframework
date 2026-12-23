# Security Policy

## Security Is Everyone's Responsibility

It is important to remember that the security of your FF! Application is
the result of the overall security of the hosting stack
(*Java*, *Application Server*), Frank!Framework itself, all Java dependencies and
your code. As such, it is your responsibility to follow a few important best
practices:

* **Keep your application up-to-date with the latest Frank!Framework release.**
  By updating your FF! Application to the latest version, you ensure that critical vulnerabilities
  are already patched and cannot be exploited in your application.

* **Evaluate your dependencies.** While Maven provides millions of reusable packages,
  it is your responsibility to choose trusted 3rd-party libraries. If you use outdated
  libraries affected by known vulnerabilities or rely on poorly maintained code,
  your application security could be in jeopardy.

* **Adopt secure coding practices.** The first line of defense for your application
  is your own code. It is highly recommended to adopt secure software development
  best practices and perform security testing before releasing your application.

## Features that are disabled by default

Some features of the Frank!Framework are disabled by default, and need to be explicitly enabled in the configuration.
These features are disabled by default because they have a risk of being exploited when enabled, and are not
recommended to be used in production environments. If you choose to enable these features, please ensure that you
understand the security implications and take appropriate measures to mitigate any risks.

This applies to the following features:

* Ladybug is disabled by default on ACC/PRD environments
* Larva is disabled by default on ACC/PRD environments
* The IAF_Util configuration should not be used outside of dev environments
* The (Log) FileViewer permissions are limited to the log directory by default

## Supported Versions

| Version | Supported          | Security Fixes*            | Minimal JRE | Released     |
|---------|--------------------|----------------------------|-------------|--------------|
| latest  | :white_check_mark: | :white_check_mark:         | Java SE 21  |              |
| 10.4.x  | :white_check_mark: | :white_check_mark:         | Java SE 21  | Dec 22, 2026 |
| 10.3.x  | :x:                | :white_check_mark:         | Java SE 21  | Oct 16, 2026 |
| 10.2.x  | :x:                | :x:                        | Java SE 21  | Jul 17, 2026 |
| 10.1.x  | :x:                | :x:                        | Java SE 21  | Apr 23, 2026 |
| 10.0.x  | :white_check_mark: | :white_check_mark:         | Java SE 21  | Feb 10, 2026 |
| 9.4.x   | :x:                | :x:                        | Java SE 17  | Dec 29, 2025 |
| 9.3.x   | :x:                | :x:                        | Java SE 17  | Oct 13, 2025 |
| 9.2.x   | :x:                | :x:                        | Java SE 17  | Jul 9, 2025  |
| 9.1.x   | :x:                | :x:                        | Java SE 17  | Apr 10, 2025 |
| 9.0.x   | :x:                | :eight_pointed_black_star: | Java SE 17  | Jan 06, 2025 |
| Older   | :x:                | :x:                        |             |              |

### Legend

:white_check_mark: Actively supported version, includes performance improvements, bugfixes and CVE updates  
:x: No longer supported, please upgrade to stay secure  
:eight_pointed_black_star: Only major CVE's and bugs will be patched

See https://insights.frankframework.org/ for a visual representation of our versions and lifecycles.

\*) Features will only be added to the latest version. Bug fixes and security updates will happen in the last major and minor versions.  
Please always update to the latest available release. CVE's are solved on a best-effort basis, on versions not older than 1 year after the initial release date (specified in the table above). For more information see our [Security monitoring procedure](https://github.com/frankframework/frankframework/wiki/Security-monitoring-procedure).

## Reporting a Vulnerability

The Frank!Framework team and our community take security bugs in the Frank!Framework seriously. We appreciate your efforts to
responsibly disclose your findings, and will make every effort to acknowledge your contributions.

If you would like to report a vulnerability in one of our products, or have security concerns regarding Frank!Framework software,
please email security@frankframework.org and include the word "SECURITY" in the subject line.

In order for us to best respond to your report, please include any of the following:

* Steps to reproduce or proof-of-concept
* Any relevant tools, including versions used
* Tool output

## CI images

In these images, dependencies are updated by dependabot in GitHub. Since we can't test those updates, we have the following process in place. When we are not preparing a release
(that is, in the last month _before_ release), we can update the dependencies in the CI images. We try to follow the following rules:

* update server versions (like DBMS's) when the client version was successfully updated in the frank framework (eg: when mysql-driver is updated to x.y, we can update mysql-server to x.y as well)
* determine the 'stable' versions before each frank framework release for the ci-images
* update patch versions when available

---

Last checked for correctness: 2026-09-04
