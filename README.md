# BioPrism Tab — Offline Biostatistics & Graphing for Android Tablets

Built specifically for biologists (B.Sc. and up) and optimized for large-screen tablets such as the **Samsung Galaxy Tab S12+** (landscape live split-pane workspace, S Pen & keyboard friendly, Samsung Multi-Window & DeX support).

## Key Features
- **100% Offline & Confidential:** Zero network permissions — safe for proprietary lab and preclinical data.
- **Smart Statistics Assistant:** Automatically checks normality (Anderson-Darling), equal variance (Brown-Forsythe), sample size, and outliers (IQR fences), recommends the safest statistical test in plain English, and generates a copy-ready **Publication Methods paragraph**.
- **Core Analyses Included:**
  - 2 Groups: Welch's t-test, Student's t-test, Paired t-test, Mann-Whitney U, Wilcoxon Signed-Rank + Cohen's d & 95% CIs
  - 3+ Groups: One-Way ANOVA, Welch's ANOVA, Kruskal-Wallis + Holm-Šídák / Dunn's pairwise multiple comparisons
  - XY Curve Fitting: 4-Parameter Logistic (4PL) Sigmoidal Dose-Response (Levenberg-Marquardt IC50/EC50 & Hill slope) + Simple Linear Regression (Pearson r & Spearman ρ) + Unknown Interpolation Calculator
  - Survival: Kaplan-Meier curves + Median survival + Log-Rank (Mantel-Cox) test & Hazard Ratio
  - Contingency (2x2): Two-sided Fisher's Exact test, Chi-Square, Odds Ratio (95% CI), and Relative Risk
- **Publication-Grade Prism Graphs & Export:**
  - Bar + Individual Data Points, Scatter + Error Bars, Box & Whisker, Violin + Points, Before-After, XY Curve Fit with IC50 guide line, Kaplan-Meier Survival, and 100% Stacked Proportions
  - Automatic significance brackets & stars (`*`, `**`, `***`, `****`)
  - Colorblind-safe Okabe-Ito, Nature/Science, Viridis, Pastel, and Grayscale print palettes
  - Export **300 DPI PNG**, **Vector SVG**, **PDF Summary Report**, and **CSV**

## How to Build the Installable `.apk`
### Option A: GitHub Actions (No Local Android Studio Required)
1. Unzip `BioPrismTab-Android-Project.zip` and upload the contents of `BioPrismTab/` to a new GitHub repository.
2. Open the **Actions** tab and run **Build BioPrism Tab APK** (runs automatically on push to `main`).
3. Download the `BioPrismTab-debug-apk` artifact (`app-debug.apk`) directly onto your Samsung Galaxy Tab S12+ and tap to install.

### Option B: Android Studio (Desktop)
1. Unzip and open the `BioPrismTab` folder in Android Studio.
2. Wait for Gradle Sync, then select **Build → Build Bundle(s) / APK(s) → Build APK(s)**.
