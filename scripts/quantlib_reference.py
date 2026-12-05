"""Independent reference values from QuantLib. Not part of the build.

Setup:  pip install -r scripts/requirements-reference.txt
Run:    python scripts/quantlib_reference.py

QuantLib works in binary floating point, so expect agreement to about 1e-10 per 100 face.
Every bond has face and redemption 100 and unadjusted dates.
"""
import QuantLib as ql

FREQ = {1: ql.Annual, 2: ql.Semiannual, 4: ql.Quarterly, 12: ql.Monthly}


def date(text):
    y, m, d = map(int, text.split("-"))
    return ql.Date(d, m, y)


def schedule(issue, maturity, months):
    return ql.Schedule(date(issue), date(maturity), ql.Period(months, ql.Months),
                       ql.NullCalendar(), ql.Unadjusted, ql.Unadjusted,
                       ql.DateGeneration.Backward, ql.Date.isEndOfMonth(date(maturity)))


def counter(name, sch):
    return {"ICMA": lambda: ql.ActualActual(ql.ActualActual.ISMA, sch),
            "30360": lambda: ql.Thirty360(ql.Thirty360.BondBasis),
            "30E360": lambda: ql.Thirty360(ql.Thirty360.EurobondBasis),
            "ACT360": ql.Actual360,
            "ACT365": ql.Actual365Fixed}[name]()


def coupon_bond(name, issue, maturity, per_year, rate, dc, settle, yld, compounding):
    sch = schedule(issue, maturity, 12 // per_year)
    day_count = counter(dc, sch)
    bond = ql.FixedRateBond(0, 100.0, sch, [rate], day_count)
    s = date(settle)
    ql.Settings.instance().evaluationDate = s
    y = ql.InterestRate(yld, day_count, ql.Compounded, FREQ[compounding])
    clean = ql.BondFunctions.cleanPrice(bond, y, s)
    accrued = bond.accruedAmount(s)
    solved = ql.BondFunctions.bondYield(
        bond, ql.BondPrice(clean, ql.BondPrice.Clean), day_count, ql.Compounded,
        FREQ[compounding], s, 1e-14, 200)
    print(f"{name:14} clean={clean:.12f} accrued={accrued:.12f} "
          f"dirty={clean + accrued:.12f} yield={solved:.12f}")


def zero_bond(name, issue, maturity, settle, yld, compounding):
    sch = schedule(issue, maturity, 12 // compounding)
    day_count = ql.ActualActual(ql.ActualActual.ISMA, sch)
    s = date(settle)
    ql.Settings.instance().evaluationDate = s
    bond = ql.ZeroCouponBond(0, ql.NullCalendar(), 100.0, date(maturity), ql.Unadjusted,
                             100.0, date(issue))
    y = ql.InterestRate(yld, day_count, ql.Compounded, FREQ[compounding])
    clean = ql.BondFunctions.cleanPrice(bond, y, s)
    print(f"{name:14} clean={clean:.12f} accrued={bond.accruedAmount(s):.12f}")


print("QuantLib", ql.__version__)
A = ("2026-01-01", "2028-01-01")
coupon_bond("par", *A, 2, 0.085, "ICMA", "2026-07-01", 0.085, 2)
coupon_bond("premium", *A, 2, 0.085, "ICMA", "2026-01-01", 0.06, 2)
coupon_bond("discount", *A, 2, 0.085, "ICMA", "2026-01-01", 0.11, 2)
coupon_bond("fractional", *A, 2, 0.085, "ICMA", "2026-12-04", 0.09, 2)
coupon_bond("annual-comp", *A, 2, 0.085, "ICMA", "2026-12-04", 0.09, 1)
coupon_bond("negative", *A, 2, 0.085, "ICMA", "2026-12-04", -0.0075, 2)
coupon_bond("annual-10y", "2025-03-15", "2035-03-15", 1, 0.07, "ICMA", "2026-12-04", 0.0725, 1)
coupon_bond("quarterly", "2026-02-15", "2031-02-15", 4, 0.092, "ICMA", "2027-04-01", 0.081, 4)
coupon_bond("monthly", "2026-01-10", "2029-01-10", 12, 0.105, "ICMA", "2026-12-04", 0.12, 12)
coupon_bond("month-end", "2026-02-28", "2031-02-28", 2, 0.078, "ICMA", "2027-09-17", 0.083, 2)
coupon_bond("30360", *A, 2, 0.085, "30360", "2026-12-04", 0.09, 2)
coupon_bond("30E360", *A, 2, 0.085, "30E360", "2026-12-04", 0.09, 2)
coupon_bond("act360", *A, 2, 0.085, "ACT360", "2026-12-04", 0.09, 2)
coupon_bond("act365", *A, 2, 0.085, "ACT365", "2026-12-04", 0.09, 2)
zero_bond("zero", "2026-01-01", "2031-01-01", "2026-01-01", 0.08, 2)
zero_bond("zero-between", "2026-01-01", "2031-01-01", "2027-03-13", 0.08, 2)


def risk(name, issue, maturity, per_year, rate, settle, yld):
    sch = schedule(issue, maturity, 12 // per_year)
    day_count = ql.ActualActual(ql.ActualActual.ISMA, sch)
    bond = ql.FixedRateBond(0, 100.0, sch, [rate], day_count)
    s = date(settle)
    ql.Settings.instance().evaluationDate = s
    y = ql.InterestRate(yld, day_count, ql.Compounded, FREQ[per_year])
    mac = ql.BondFunctions.duration(bond, y, ql.Duration.Macaulay, s)
    mod = ql.BondFunctions.duration(bond, y, ql.Duration.Modified, s)
    cvx = ql.BondFunctions.convexity(bond, y, s)
    print(f"{name:14} macaulay={mac:.12f} modified={mod:.12f} convexity={cvx:.12f}")


risk("risk-semi", *A, 2, 0.085, "2026-12-04", 0.09)
risk("risk-10y", "2025-03-15", "2035-03-15", 1, 0.07, "2026-12-04", 0.0725)
risk("risk-quarterly", "2026-02-15", "2031-02-15", 4, 0.092, "2027-04-01", 0.081)
risk("risk-negative", *A, 2, 0.085, "2026-12-04", -0.0075)


def on_curve(name, issue, maturity, per_year, rate):
    """Continuously compounded zero curve, linear in zero rates, ACT/365F."""
    today = date("2026-12-04")
    ql.Settings.instance().evaluationDate = today
    nodes = [today, date("2027-06-04"), date("2028-12-04"), date("2031-12-04"),
             date("2036-12-04")]
    rates = [0.065, 0.065, 0.070, 0.073, 0.075]
    curve = ql.ZeroCurve(nodes, rates, ql.Actual365Fixed(), ql.NullCalendar(), ql.Linear(),
                         ql.Continuous)
    sch = schedule(issue, maturity, 12 // per_year)
    bond = ql.FixedRateBond(0, 100.0, sch, [rate], ql.ActualActual(ql.ActualActual.ISMA, sch))
    bond.setPricingEngine(ql.DiscountingBondEngine(ql.YieldTermStructureHandle(curve)))
    print(f"{name:14} dirty={bond.NPV():.12f}")


on_curve("curve-semi", "2026-01-01", "2031-01-01", 2, 0.085)
on_curve("curve-annual", "2025-03-15", "2035-03-15", 1, 0.07)
