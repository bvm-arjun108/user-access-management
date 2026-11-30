# Postman

Import the collection and Local environment. No token is required.

Run the collection in order against http://localhost:8082. The first request creates fresh employee/event IDs. It covers provisioning, role changes, retries, termination, correction, and rehire.

CLI: `newman run postman/Pharos-UAM.postman_collection.json -e postman/Local.postman_environment.json`.

Collection-level checks verify X-Correlation-ID on every response and matching correlationId in error bodies.

The internal employee GET returns `employee` and `assignments`. The collection also checks one unique Okta ID per employee, rejects identity changes, and verifies role changes do not affect another employee.

Incoming roles may include optional assignedAt from iPass; assignmentStatus is not sent. Internal assignment reads show firstObservedAt/removalObservedAt and the opening/closing event IDs. Event lookup returns the original payload for audit.
