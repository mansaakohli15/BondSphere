"""Independent reference values for the demand regression, from NumPy and SciPy.

Not part of the build. Setup: pip install -r scripts/requirements-reference.txt
The eight observations are SYNTHETIC.
"""
import numpy as np
from scipy import stats

P = np.array([95.0, 96.5, 98.0, 99.0, 100.0, 101.5, 103.0, 105.0])
Q = np.array([1180.0, 1150.0, 1105.0, 1098.0, 1050.0, 1031.0, 990.0, 955.0])
x, y = np.log(P), np.log(Q)
n = len(x)
fit = stats.linregress(x, y)
X = np.column_stack([np.ones(n), x])
coef = np.linalg.lstsq(X, y, rcond=None)[0]
e = y - X @ coef
H = X @ np.linalg.inv(X.T @ X) @ X.T
h = np.diag(H)
s2 = e @ e / (n - 2)
crit = stats.t.ppf(0.975, n - 2)
print("alpha", repr(fit.intercept), "se", repr(fit.intercept_stderr))
print("beta", repr(fit.slope), "se", repr(fit.stderr))
print("r2", repr(fit.rvalue ** 2), "p", repr(fit.pvalue), "crit", repr(crit))
print("ci", repr(fit.slope - crit * fit.stderr), repr(fit.slope + crit * fit.stderr))
print("dw", repr(np.sum(np.diff(e) ** 2) / (e @ e)))
print("h0", repr(h[0]), "cook0", repr(e[0] ** 2 * h[0] / (2 * s2 * (1 - h[0]) ** 2)))
keep = np.arange(n) != 0
c1 = np.linalg.lstsq(X[keep], y[keep], rcond=None)[0]
e1 = y[keep] - X[keep] @ c1
print("stud0", repr(e[0] / np.sqrt(e1 @ e1 / (n - 3) * (1 - h[0]))))
for level, df in ((0.95, 1), (0.95, 5), (0.99, 8), (0.95, 30), (0.90, 1000), (0.999, 2)):
    print("t", level, df, repr(stats.t.ppf(1 - (1 - level) / 2, df)))
