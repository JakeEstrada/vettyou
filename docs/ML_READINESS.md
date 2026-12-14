# Machine learning readiness

Phase 12. This is a data note. No model is trained. No Python service is added. Personalization stays retrieval for the signed-in account.

## What a later model could use

Rows that already exist, scoped by `user_id`:

- Application status, the time it was saved, and the posting it points at.
- The frozen Vettyou estimate on `applications.sent_score`, saved the first time status becomes `applied`. That number is this product's coverage estimate. It is not an employer score and it is not a label for hire or rejection.
- Requirement text, importance, and support (`direct`, `transferable`, `partial`, `none`) on the posting the account saved.
- A learning mark (`interested`, `learning`, `practicing`, `completed`). A mark is a study note. It is not evidence and it is not an outcome.

## What must not be a feature or a label

- Unanswered applications (`no_reply`) are not negative labels. The rejection rate already leaves them out, along with `draft` and `applied`. Silence is not a rejection.
- A job posting, an outside review, and an email are not evidence about the person. Do not treat posting text as a skill the person has.
- Do not use the outcome you are predicting as an input. Status, later status events, and anything written after the decision are leakage if the question is "what happened next."
- The frozen score is known at apply time. It may describe the resume. It does not describe the employer's decision.
- Do not train one shared model on private text from many accounts. A later model, if one is ever trained, uses only the account that asked for it, or uses synthetic fixtures.

## What this document does not do

It does not choose an algorithm, a feature store, or a training job. It does not add columns. The next migration after V23 is V24, and this note does not need one.
