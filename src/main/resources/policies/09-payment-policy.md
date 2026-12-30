# Payment Policy
Document ID: PAY-01
Effective Date: 2026-01-01

## Section 1 - Payment Verification
Refunds require a successfully captured payment.

## Section 2 - Refund Limit
Cumulative refunds cannot exceed the original
captured payment amount.

## Section 3 - Duplicate Refund Prevention
Every refund execution requires a unique idempotency
key associated with the approved operation.
Repeated execution of the same approved operation
must not create another refund.

## Section 4 - Human Approval
All operations that modify order, shipment or refund
records require explicit human confirmation.

## Section 5 - Payment Method
Refunds must be issued to the original payment method.
