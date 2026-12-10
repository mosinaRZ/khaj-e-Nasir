// Package jalali converts between the Gregorian and Jalali (Persian)
// calendars and computes Jalali month ranges. All persisted instants stay
// in UTC; this package only interprets them for Jalali-aware business rules
// (payroll months, reports, display strings).
package jalali

import (
	"fmt"
	"time"

	"khajenasir-man/internal/pkg/timex"
)

// Date is a calendar date in the Jalali calendar.
type Date struct{ Year, Month, Day int }

// breaks holds the Jalali leap-year break years used by the 33-year cycle
// algorithm (port of the well-known jalaali-js algorithm).
var breaks = []int{-61, 9, 38, 199, 426, 686, 756, 818, 1111, 1181, 1210, 1635, 2060, 2097, 2192, 2262, 2324, 2394, 2456, 3178}

// jalCal returns the leap status, the Gregorian year and the March day on
// which Jalali year jy starts.
func jalCal(jy int) (leap, gy, march int) {
	gy = jy + 621
	leapJ := -14
	jp := breaks[0]
	jump := 0
	for i := 1; i < len(breaks); i++ {
		jm := breaks[i]
		jump = jm - jp
		if jy < jm {
			break
		}
		leapJ += (jump/33)*8 + (jump%33)/4
		jp = jm
	}
	n := jy - jp
	leapJ += (n/33)*8 + ((n%33)+3)/4
	if jump%33 == 4 && jump-n == 4 {
		leapJ++
	}
	leapG := gy/4 - ((gy/100+1)*3)/4 - 150
	march = 20 + leapJ - leapG
	if jump-n < 6 {
		n = n - jump + ((jump+4)/33)*33
	}
	leap = (((n + 1) % 33) - 1) % 4
	if leap == -1 {
		leap = 4
	}
	return leap, gy, march
}

// g2d converts a Gregorian date to a Julian day number.
func g2d(gy, gm, gd int) int {
	d := (gy+(gm-8)/6+100100)*1461/4 + (153*((gm+9)%12)+2)/5 + gd - 34840408
	d = d - (gy+100100+(gm-8)/6)/100*3/4 + 752
	return d
}

// d2g converts a Julian day number to a Gregorian date.
func d2g(jdn int) (gy, gm, gd int) {
	j := 4*jdn + 139361631
	j = j + (4*jdn+183187720)/146097*3/4*4 - 3908
	i := (j%1461)/4*5 + 308
	gd = (i%153)/5 + 1
	gm = (i/153)%12 + 1
	gy = j/1461 - 100100 + (8-gm)/6
	return gy, gm, gd
}

// j2d converts a Jalali date to a Julian day number.
func j2d(jy, jm, jd int) int {
	_, gy, march := jalCal(jy)
	return g2d(gy, 3, march) + (jm-1)*31 - jm/7*(jm-7) + jd - 1
}

// d2j converts a Julian day number to a Jalali date.
func d2j(jdn int) Date {
	gy, _, _ := d2g(jdn)
	jy := gy - 621
	leap, _, march := jalCal(jy)
	jdn1f := g2d(gy, 3, march)
	k := jdn - jdn1f
	if k >= 0 {
		if k <= 185 {
			return Date{jy, 1 + k/31, k%31 + 1}
		}
		k -= 186
	} else {
		jy--
		k += 179
		if leap == 1 {
			k++
		}
	}
	return Date{jy, 7 + k/30, k%30 + 1}
}

// FromGregorian converts a Gregorian calendar date to a Jalali date.
func FromGregorian(gy, gm, gd int) Date { return d2j(g2d(gy, gm, gd)) }

// FromTime returns the Jalali date of the Tehran-local day containing t.
func FromTime(t time.Time) Date {
	l := t.In(timex.Tehran)
	return FromGregorian(l.Year(), int(l.Month()), l.Day())
}

// ToGregorian converts a Jalali date to a Gregorian date.
func ToGregorian(d Date) (int, int, int) { return d2g(j2d(d.Year, d.Month, d.Day)) }

// ToTime returns UTC midnight of the Gregorian date equal to the Jalali date d.
func ToTime(d Date) time.Time {
	gy, gm, gd := ToGregorian(d)
	return time.Date(gy, time.Month(gm), gd, 0, 0, 0, 0, time.UTC)
}

// String formats the date as "YYYY-MM-DD" using ASCII digits.
func (d Date) String() string { return fmt.Sprintf("%04d-%02d-%02d", d.Year, d.Month, d.Day) }

// Parse parses a "YYYY-MM-DD" Jalali date string.
func Parse(s string) (Date, error) {
	var d Date
	if _, err := fmt.Sscanf(s, "%d-%d-%d", &d.Year, &d.Month, &d.Day); err != nil {
		return Date{}, fmt.Errorf("invalid jalali date %q", s)
	}
	if d.Month < 1 || d.Month > 12 || d.Day < 1 || d.Day > 31 {
		return Date{}, fmt.Errorf("jalali date %q out of range", s)
	}
	return d, nil
}

// MonthRange returns the UTC instants [start, end) that bound the given
// Jalali month, interpreted in Tehran local time.
func MonthRange(year, month int) (time.Time, time.Time) {
	start := tehranMidnight(Date{year, month, 1})
	ny, nm := year, month+1
	if nm > 12 {
		ny, nm = year+1, 1
	}
	return start, tehranMidnight(Date{ny, nm, 1})
}

// tehranMidnight returns the UTC instant of Tehran-local midnight on d.
func tehranMidnight(d Date) time.Time {
	gy, gm, gd := ToGregorian(d)
	return time.Date(gy, time.Month(gm), gd, 0, 0, 0, 0, timex.Tehran).UTC()
}
