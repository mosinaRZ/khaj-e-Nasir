package domain

import (
	"time"

	"khajenasir-man/internal/platform/mongox"
)

// Fee is the tuition owed by a student for a course (amounts in rials).
type Fee struct {
	mongox.Base `bson:",inline"`
	CourseID    string `bson:"courseId" json:"courseId"`
	StudentID   string `bson:"studentId" json:"studentId"`
	Total       int64  `bson:"total" json:"total"`
	Discount    int64  `bson:"discount" json:"discount"`
	Note        string `bson:"note,omitempty" json:"note,omitempty"`
}

// Installment is one scheduled part of a fee.
type Installment struct {
	mongox.Base `bson:",inline"`
	FeeID       string    `bson:"feeId" json:"feeId"`
	StudentID   string    `bson:"studentId" json:"studentId"`
	Seq         int       `bson:"seq" json:"seq"`
	DueDate     time.Time `bson:"dueDate" json:"dueDate"`
	Amount      int64     `bson:"amount" json:"amount"`
}

// PaymentRecord is a recorded (not processed) payment; reversals are
// separate records with negative amounts.
type PaymentRecord struct {
	mongox.Base   `bson:",inline"`
	StudentID     string    `bson:"studentId" json:"studentId"`
	FeeID         string    `bson:"feeId,omitempty" json:"feeId,omitempty"`
	InstallmentID string    `bson:"installmentId,omitempty" json:"installmentId,omitempty"`
	Amount        int64     `bson:"amount" json:"amount"`
	PaidAt        time.Time `bson:"paidAt" json:"paidAt"`
	Method        string    `bson:"method" json:"method"` // cash | card_to_card | pos | other
	Reference     string    `bson:"reference,omitempty" json:"reference,omitempty"`
	ReceiptNo     string    `bson:"receiptNo" json:"receiptNo"`
	Note          string    `bson:"note,omitempty" json:"note,omitempty"`
	ReversalOf    string    `bson:"reversalOf,omitempty" json:"reversalOf,omitempty"`
}

// Expense is an institute expense; reversals are negative records.
type Expense struct {
	mongox.Base `bson:",inline"`
	Category    string    `bson:"category" json:"category"`
	Title       string    `bson:"title" json:"title"`
	Amount      int64     `bson:"amount" json:"amount"`
	SpentAt     time.Time `bson:"spentAt" json:"spentAt"`
	Note        string    `bson:"note,omitempty" json:"note,omitempty"`
	ReversalOf  string    `bson:"reversalOf,omitempty" json:"reversalOf,omitempty"`
}

// Ledger entry kinds and directions.
const (
	LedgerFee     = "fee"
	LedgerPayment = "payment"
	LedgerExpense = "expense"
	LedgerPayroll = "payroll"
	DirIn         = "in"
	DirOut        = "out"
)

// LedgerEntry is an immutable line of the institute's financial ledger.
type LedgerEntry struct {
	mongox.Base `bson:",inline"`
	Kind        string    `bson:"kind" json:"kind"`
	Direction   string    `bson:"direction" json:"direction"`
	Amount      int64     `bson:"amount" json:"amount"` // signed: reversals are negative
	RefType     string    `bson:"refType" json:"refType"`
	RefID       string    `bson:"refId" json:"refId"`
	StudentID   string    `bson:"studentId,omitempty" json:"studentId,omitempty"`
	StaffID     string    `bson:"staffId,omitempty" json:"staffId,omitempty"`
	At          time.Time `bson:"at" json:"at"`
	Memo        string    `bson:"memo,omitempty" json:"memo,omitempty"`
}
