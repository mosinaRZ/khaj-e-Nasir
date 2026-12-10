package calendar

import (
	"strings"
	"time"
)

// icsEscape escapes text values for iCalendar.
func icsEscape(s string) string {
	r := strings.NewReplacer(`\`, `\\`, ";", `\;`, ",", `\,`, "\n", `\n`)
	return r.Replace(s)
}

// ToICS renders events as an iCalendar document (UTC times) so users can
// subscribe from Google Calendar or other apps.
func ToICS(events []Event, name string) string {
	var b strings.Builder
	b.WriteString("BEGIN:VCALENDAR\r\nVERSION:2.0\r\nPRODID:-//Khajenasir Man//Calendar//FA\r\nCALSCALE:GREGORIAN\r\n")
	b.WriteString("X-WR-CALNAME:" + icsEscape(name) + "\r\n")
	stamp := time.Now().UTC().Format("20060102T150405Z")
	for _, e := range events {
		b.WriteString("BEGIN:VEVENT\r\n")
		b.WriteString("UID:" + e.Type + "-" + e.RefID + "-" + e.Start.UTC().Format("20060102T150405Z") + "@khajenasir-man\r\n")
		b.WriteString("DTSTAMP:" + stamp + "\r\n")
		b.WriteString("DTSTART:" + e.Start.UTC().Format("20060102T150405Z") + "\r\n")
		b.WriteString("DTEND:" + e.End.UTC().Format("20060102T150405Z") + "\r\n")
		b.WriteString("SUMMARY:" + icsEscape(e.Title) + "\r\n")
		b.WriteString("END:VEVENT\r\n")
	}
	b.WriteString("END:VCALENDAR\r\n")
	return b.String()
}
