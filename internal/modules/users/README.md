# users

People of the institute: students, guardians and staff.

- Collections: `users`, `relations` (guardian -> student).
- **No self-registration and no self-editing.** Only holders of `users.create` / `users.update` change data.
- National ID is validated (check digit) and unique; phone is normalized to `09XXXXXXXXX` and unique.
- A student without own phone is a **profile without login**; everything is viewed through the guardian's account.
- Sensitive fields (national ID, birth date) are returned only to self/guardian or `users.view_sensitive`.
- Events: publishes `user.created` (rbac auto-assigns the student/guardian role) and `user.deactivated` (auth revokes sessions).

| Method | Path | Permission |
|---|---|---|
| GET | /v1/me | authenticated |
| POST | /v1/users | users.create |
| GET | /v1/users | users.view |
| GET/PATCH | /v1/users/{id} | self/guardian/users.view; users.update |
| POST | /v1/users/{id}/(de)activate | users.deactivate |
| GET/POST/DELETE | /v1/users/{id}/children[/{studentId}] | view / users.relations.manage |
| GET/POST | /v1/users/{id}/photo | view / users.update |

Other modules use: `Subjects`, `ChildrenOf`, `GuardiansOf`, `IsGuardianOf`, `PhonesFor`, `DisplayNames`.
