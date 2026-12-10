package finance

import (
	"context"
	"fmt"
	"html"
	"strings"

	"khajenasir-man/internal/domain"
	"khajenasir-man/internal/pkg/jalali"
	"khajenasir-man/internal/pkg/persian"
)

// methodLabels are the Persian labels of payment methods.
var methodLabels = map[string]string{"cash": "نقدی", "card_to_card": "کارت به کارت", "pos": "کارتخوان", "other": "سایر"}

// ReceiptHTML renders a printable RTL receipt (the client prints it to PDF).
func (s *Service) ReceiptHTML(ctx context.Context, p *domain.PaymentRecord) (string, error) {
	names, err := s.dir.DisplayNames(ctx, []string{p.StudentID})
	if err != nil {
		return "", err
	}
	date := persian.Digits(jalali.FromTime(p.PaidAt).String())
	var b strings.Builder
	b.WriteString(`<!doctype html><html lang="fa" dir="rtl"><head><meta charset="utf-8"><title>رسید پرداخت</title>`)
	b.WriteString(`<style>body{font-family:Tahoma,sans-serif;max-width:480px;margin:24px auto}td{padding:6px 4px;border-bottom:1px solid #ddd}</style></head><body>`)
	b.WriteString(`<h2>رسید پرداخت - آموزشگاه خواجه نصیر</h2><table width="100%">`)
	row := func(k, v string) { fmt.Fprintf(&b, "<tr><td>%s</td><td>%s</td></tr>", html.EscapeString(k), html.EscapeString(v)) }
	row("شماره رسید", persian.Digits(p.ReceiptNo))
	row("نام دانش‌آموز", names[p.StudentID])
	row("مبلغ (ریال)", persian.Money(p.Amount))
	row("تاریخ پرداخت", date)
	row("روش پرداخت", methodLabels[p.Method])
	if p.Reference != "" {
		row("شماره پیگیری", persian.Digits(p.Reference))
	}
	if p.Note != "" {
		row("توضیحات", p.Note)
	}
	b.WriteString(`</table></body></html>`)
	return b.String(), nil
}
