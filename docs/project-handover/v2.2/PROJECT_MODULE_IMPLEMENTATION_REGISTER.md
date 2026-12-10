# Project Module Implementation Register (V2.2)

**Inspection date:** 2026-12-10 (V2.2 HRMS Wave Update)  
**Branch tip:** `feature/java-backend-integration` @ `17840b87`  
**LPR tip:** `d7c9cc3f19c624fefc8061a2dcafb4b1a28fb406`  
**No branch switch / commit / push / migration / production access**  

**Supersedes V2.0 module status where this file conflicts (esp. CADM-07).**  
V2.0 preserved at `docs/project-handover/v2/`.


## CADM-07 chronological reconciliation (mandatory)

### Timeline (VERIFIED Git)

| When | Commit | What happened |
| --- | --- | --- |
| 2026-12-03 | `99a44304` (registry birth) | CADM-07 row = **Not started** |
| ~2026-12-07 | `e0aaff55` | **Only** `docs/user-stories/CADM-07_User_Stories.csv` added |
| 2026-12-07 16:21 IST | `8c54812c` | Registry flipped to **Built in DEV (constrained V1)** citing non-existent `cadm-07-audit-compliance-service` tests **19/19** and `docs/cadm/cadm-07/STEP0_REPORT.md` / `BUILD_REPORT.md` |
| 2026-12-07 16:36 IST | `b7b5c28c` | CADM-08 foundation also inserts **start_stack** CADM-07 launch block (`Cadm07Application` :8113) + Gateway `/api/v1/cadm/07` **without adding service sources** |
| 2026-12-07 | `f6ed4184` era | Middleware allowlist path for `/college/audit-compliance`; nav entries; **still no page.tsx** |
| Tip `17840b87` | — | Service/UI/BFF/migration/reports **still absent**; stories CSV present |

### Seven-way status (must stay consistent across all V2.1 reports)

| Dimension | Status | Evidence class |
| --- | --- | --- |
| 1. Historical implementation in Git | **Never committed** as Java/UI/SQL | VERIFIED absence across `git log --all` / object path search |
| 2. Current branch implementation | Wiring only (gateway, start_stack stub, middleware, nav) | VERIFIED |
| 3. Current working tree | Same as tip; no untracked cadm-07 service | VERIFIED |
| 4. Database implementation | No `*cadm07*` migration files | VERIFIED |
| 5. Runtime availability | Cannot start (no classpath/module) | VERIFIED by absence |
| 6. Demonstrated functionality | Headed/unit artefacts **NOT FOUND** in repo | CONFLICTING vs registry REPORTED claims |
| 7. STM-06 evidence-storage dependency | CC-03 HELD/PARK in stories; STM-06 storage exists for student docs | DOCUMENTED stories; STM-06 REPORTED separately |

### Interpretation of earlier “tests/demos”

Claims of 19/19 (registry) or external recall of 23/23 + 14/14 headed: **no artefacts in any reachable Git commit**. Possibilities: (a) documentation error during CADM-08 Step0 registry update; (b) local-only work never committed/pushed. **Cannot prove (b).** Label: **CONFLICTING / NOT FOUND in repository**.

### Do / Don’t

- Do **not** invent CADM-07 operator steps.  
- Do **not** say CADM-07 “never existed” as an *idea* (stories + wiring exist).  
- Do say **product implementation was never landed on the inspected remotes**.


## Dimension model (apply per module)

Specification · Design · Frontend · Backend · API/Gateway · Database · Security · Build · Test · Runtime · Workflow · Demo · Production — each with its own evidence label. Never promote whole module to Demo-verified from one dimension.

## Catalogue (from tip registry + overlays)





|
 
C
o
d
e
 
|
 
N
a
m
e
 
|
 
R
e
g
i
s
t
r
y
 
s
t
a
t
u
s
 
(
+
 
a
u
d
i
t
 
o
v
e
r
l
a
y
)
 
|
 
E
v
i
d
e
n
c
e
 
c
l
a
s
s
 
|
 
W
h
a
t
 
e
x
i
s
t
s
 
(
a
b
b
r
e
v
)
 
|
 
K
n
o
w
n
 
g
a
p
s
 
(
a
b
b
r
e
v
)
 
|


|
 
-
-
-
 
|
 
-
-
-
 
|
 
-
-
-
 
|
 
-
-
-
 
|
 
-
-
-
 
|
 
-
-
-
 
|


|
 
I
A
D
M
-
0
1
 
|
 
I
n
s
t
i
t
u
t
e
 
&
 
T
e
n
a
n
t
 
L
i
f
e
c
y
c
l
e
 
|
 
D
e
m
o
-
v
e
r
i
f
i
e
d
 
|
 
R
E
P
O
R
T
E
D
 
|
 
S
e
r
v
i
c
e
 
:
8
0
9
9
 
(
/
a
p
i
/
v
1
/
i
a
d
m
/
0
1
/
*
:
 
/
i
n
s
t
i
t
u
t
e
s
,
 
/
o
n
b
o
a
r
d
i
n
g
,
 
/
s
u
s
p
e
n
d
,
 
/
r
e
a
c
t
i
v
a
t
e
)
;
 
U
I
 
/
p
l
a
t
f
o
r
m
/
i
n
s
t
i
t
u
t
e
s
,
 
/
p
l
a
t
f
o
r
m
/
i
n
s
t
i
t
u
t
e
s
/
n
e
w
,
 
/
p
l
a
t
f
o
r
m
/
i
n
s
t
i
t
u
t
e
s
/
[
i
d
]
;
 
t
a
b
l
e
s
 
c
o
r
e
.
t
e
n
a
n
t
s
,
 
c
o
r
e
.
c
o
l
l
e
g
e
s
,
 
p
l
a
t
.
i
n
s
t
i
t
u
t
e
_
l
i
f
e
c
y
c
 
|
 
1
 
u
n
i
t
 
t
e
s
t
 
c
l
a
s
s
;
 
v
e
r
i
f
y
 
f
u
l
l
 
l
i
v
e
 
d
e
m
o
 
c
o
v
e
r
a
g
e
 
i
f
 
n
e
e
d
e
d
 
|


|
 
I
A
D
M
-
0
2
 
|
 
P
l
a
t
f
o
r
m
 
C
o
n
f
i
g
u
r
a
t
i
o
n
 
|
 
D
e
m
o
-
v
e
r
i
f
i
e
d
 
|
 
R
E
P
O
R
T
E
D
 
|
 
S
e
r
v
i
c
e
 
:
8
1
0
0
 
(
/
a
p
i
/
v
1
/
i
a
d
m
/
0
2
/
*
:
 
/
c
o
n
f
i
g
u
r
a
t
i
o
n
s
,
 
/
c
a
t
a
l
o
g
u
e
,
 
/
d
e
f
i
n
i
t
i
o
n
s
,
 
/
d
r
a
f
t
s
,
 
/
v
e
r
s
i
o
n
s
,
 
/
p
o
l
i
c
i
e
s
,
 
/
d
e
l
e
g
a
t
i
o
n
s
)
;
 
U
I
 
/
p
l
a
t
f
o
r
m
/
c
o
n
f
i
g
u
r
a
t
i
o
n
/
*
;
 
t
a
b
l
e
s
 
c
f
g
.
c
a
t
a
l
o
g
,
 
c
f
g
.
d
r
a
f
t
,
 
c
f
g
.
p
o
l
i
c
y
,
 
c
f
g
.
d
e
l
e
g
a
t
i
o
n
 
|
 
N
o
n
e
 
n
o
t
e
d
 
i
n
 
c
o
d
e
 
s
c
a
n
 
|


|
 
I
A
D
M
-
0
3
 
|
 
I
d
e
n
t
i
t
y
 
&
 
A
c
c
e
s
s
 
G
o
v
e
r
n
a
n
c
e
 
|
 
D
e
m
o
-
v
e
r
i
f
i
e
d
 
|
 
R
E
P
O
R
T
E
D
 
|
 
S
e
r
v
i
c
e
 
:
8
1
0
1
 
(
/
a
p
i
/
v
1
/
i
a
d
m
/
0
3
/
*
:
 
/
r
e
g
i
s
t
e
r
,
 
/
h
o
l
d
e
r
s
,
 
/
m
a
t
r
i
x
,
 
/
r
e
q
u
e
s
t
s
,
 
/
r
e
v
i
e
w
s
,
 
/
d
e
l
e
g
a
t
i
o
n
s
)
;
 
U
I
 
/
p
l
a
t
f
o
r
m
/
i
d
e
n
t
i
t
y
/
*
,
 
/
i
n
s
t
i
t
u
t
i
o
n
/
a
c
c
e
s
s
/
*
;
 
t
a
b
l
e
s
 
i
a
m
.
*
 
+
 
p
l
a
t
.
i
a
d
m
0
3
_
*
 
|
 
L
e
g
a
c
y
 
v
1
4
 
c
a
t
a
l
o
g
 
c
h
a
n
g
e
s
 
n
o
t
e
d
 
i
n
 
v
2
 
e
v
i
d
e
n
c
e
 
|


|
 
I
A
D
M
-
0
4
 
|
 
S
u
b
s
c
r
i
p
t
i
o
n
 
B
i
l
l
i
n
g
 
&
 
E
n
t
i
t
l
e
m
e
n
t
s
 
|
 
D
e
m
o
-
v
e
r
i
f
i
e
d
 
|
 
R
E
P
O
R
T
E
D
 
|
 
S
e
r
v
i
c
e
 
:
8
1
0
2
 
(
/
a
p
i
/
v
1
/
i
a
d
m
/
0
4
/
*
:
 
/
p
l
a
n
s
,
 
/
f
e
a
t
u
r
e
-
f
l
a
g
s
,
 
/
s
u
b
s
c
r
i
p
t
i
o
n
s
,
 
/
e
n
t
i
t
l
e
m
e
n
t
s
/
c
h
e
c
k
,
 
/
a
c
c
e
s
s
-
g
a
t
e
,
 
/
i
n
v
o
i
c
e
s
)
;
 
U
I
 
/
p
l
a
t
f
o
r
m
/
b
i
l
l
i
n
g
,
 
/
i
n
s
t
i
t
u
t
i
o
n
/
b
i
l
l
i
n
g
;
 
t
a
b
l
e
s
 
b
i
l
l
i
n
g
.
*
,
 
p
l
a
t
.
p
l
a
n
s
 
|
 
N
o
n
e
 
n
o
t
e
d
 
i
n
 
c
o
d
e
 
s
c
a
n
 
|


|
 
I
A
D
M
-
0
5
 
|
 
D
a
t
a
 
G
o
v
e
r
n
a
n
c
e
 
&
 
P
r
i
v
a
c
y
 
|
 
D
e
m
o
-
v
e
r
i
f
i
e
d
 
|
 
R
E
P
O
R
T
E
D
 
|
 
S
e
r
v
i
c
e
 
:
8
1
0
3
 
(
/
a
p
i
/
v
1
/
i
a
d
m
/
0
5
/
*
:
 
/
c
l
a
s
s
i
f
i
c
a
t
i
o
n
s
,
 
/
r
e
t
e
n
t
i
o
n
-
r
u
l
e
s
,
 
/
p
r
i
v
a
c
y
-
p
o
l
i
c
i
e
s
,
 
/
r
e
q
u
e
s
t
s
,
 
/
e
x
p
o
r
t
s
,
 
/
e
r
a
s
u
r
e
s
,
 
/
s
h
a
r
i
n
g
)
;
 
U
I
 
/
p
l
a
t
f
o
r
m
/
g
o
v
e
r
n
a
n
c
e
/
*
,
 
/
i
n
s
t
i
t
u
t
i
o
n
/
g
o
v
e
r
n
a
n
c
e
;
 
t
a
b
l
e
s
 
g
o
v
.
*
 
|
 
N
o
n
e
 
n
o
t
e
d
 
i
n
 
c
o
d
e
 
s
c
a
n
 
|


|
 
I
A
D
M
-
0
6
 
|
 
P
l
a
t
f
o
r
m
 
A
n
a
l
y
t
i
c
s
 
&
 
U
s
a
g
e
 
I
n
s
i
g
h
t
s
 
|
 
D
e
m
o
-
v
e
r
i
f
i
e
d
 
|
 
R
E
P
O
R
T
E
D
 
|
 
S
e
r
v
i
c
e
 
:
8
1
0
4
 
(
/
a
p
i
/
v
1
/
i
a
d
m
/
0
6
/
*
:
 
/
c
a
t
a
l
o
g
u
e
,
 
/
o
v
e
r
v
i
e
w
/
p
l
a
t
f
o
r
m
,
 
/
o
v
e
r
v
i
e
w
/
i
n
s
t
i
t
u
t
e
,
 
/
c
o
m
p
a
r
i
s
o
n
,
 
/
t
r
e
n
d
s
,
 
/
e
x
p
o
r
t
s
)
;
 
U
I
 
/
p
l
a
t
f
o
r
m
/
a
n
a
l
y
t
i
c
s
/
*
,
 
/
i
n
s
t
i
t
u
t
i
o
n
/
a
n
a
l
y
t
i
c
s
 
|
 
N
o
n
e
 
n
o
t
e
d
 
i
n
 
c
o
d
e
 
s
c
a
n
 
|


|
 
I
A
D
M
-
0
7
 
|
 
S
e
c
u
r
i
t
y
 
&
 
C
o
m
p
l
i
a
n
c
e
 
G
o
v
e
r
n
a
n
c
e
 
|
 
D
e
m
o
-
v
e
r
i
f
i
e
d
 
|
 
R
E
P
O
R
T
E
D
 
|
 
S
e
r
v
i
c
e
 
:
8
1
0
5
 
(
/
a
p
i
/
v
1
/
i
a
d
m
/
0
7
/
*
:
 
/
p
o
s
t
u
r
e
/
o
v
e
r
v
i
e
w
,
 
/
s
t
a
n
d
a
r
d
s
,
 
/
f
i
n
d
i
n
g
s
,
 
/
r
i
s
k
s
,
 
/
a
l
e
r
t
s
,
 
/
s
i
g
n
a
l
s
/
d
e
n
i
a
l
s
,
 
/
e
x
c
e
p
t
i
o
n
s
,
 
/
c
o
n
t
r
o
l
s
)
;
 
U
I
 
/
p
l
a
t
f
o
r
m
/
s
e
c
u
r
i
t
y
/
*
,
 
/
i
n
s
t
i
t
u
t
i
o
n
/
s
e
c
u
r
i
t
y
;
 
t
a
b
l
e
s
 
s
e
c
.
*
 
|
 
N
o
n
e
 
n
o
t
e
d
 
i
n
 
c
o
d
e
 
s
c
a
n
 
|


|
 
I
A
D
M
-
0
8
 
|
 
A
u
d
i
t
 
H
e
a
l
t
h
 
&
 
O
p
e
r
a
t
i
o
n
s
 
O
v
e
r
s
i
g
h
t
 
|
 
D
e
m
o
-
v
e
r
i
f
i
e
d
 
|
 
R
E
P
O
R
T
E
D
 
|
 
S
e
r
v
i
c
e
 
:
8
1
0
6
 
(
/
a
p
i
/
v
1
/
i
a
d
m
/
0
8
/
*
:
 
/
h
e
a
l
t
h
/
t
a
r
g
e
t
s
,
 
/
h
e
a
l
t
h
/
o
v
e
r
v
i
e
w
,
 
/
a
u
d
i
t
/
s
e
a
r
c
h
,
 
/
a
l
e
r
t
s
,
 
/
i
a
d
m
0
7
/
e
v
i
d
e
n
c
e
,
 
/
s
l
a
)
;
 
U
I
 
/
p
l
a
t
f
o
r
m
/
a
u
d
i
t
,
 
/
p
l
a
t
f
o
r
m
/
o
p
e
r
a
t
i
o
n
s
;
 
t
a
b
l
e
s
 
a
u
d
i
t
.
e
v
e
n
t
s
,
 
a
u
d
i
t
.
l
o
g
_
e
v
e
n
t
 
|
 
C
A
D
M
0
3
_
*
 
v
e
r
i
f
i
e
d
 
i
n
 
/
p
l
a
t
f
o
r
m
/
o
p
e
r
a
t
i
o
n
s
 
a
u
d
i
t
 
s
e
a
r
c
h
 
(
5
0
 
r
o
w
s
)
 
|


|
 
C
A
D
M
-
0
1
 
|
 
C
o
l
l
e
g
e
 
P
r
o
f
i
l
e
 
&
 
C
o
n
f
i
g
u
r
a
t
i
o
n
 
|
 
D
e
m
o
-
v
e
r
i
f
i
e
d
 
|
 
R
E
P
O
R
T
E
D
 
|
 
S
e
r
v
i
c
e
 
:
8
1
0
7
 
(
/
a
p
i
/
v
1
/
c
a
d
m
/
0
1
/
*
:
 
/
o
v
e
r
v
i
e
w
,
 
/
p
r
o
f
i
l
e
,
 
/
e
f
f
e
c
t
i
v
e
-
c
o
n
f
i
g
,
 
/
c
o
l
l
e
g
e
s
,
 
/
h
i
s
t
o
r
y
,
 
/
s
a
v
e
,
 
/
s
e
t
t
i
n
g
s
)
;
 
U
I
 
/
c
o
l
l
e
g
e
/
p
r
o
f
i
l
e
;
 
t
a
b
l
e
s
 
c
a
d
m
0
1
.
p
r
o
f
i
l
e
,
 
c
a
d
m
0
1
.
c
o
n
f
i
g
,
 
c
a
d
m
0
1
.
h
i
s
t
o
r
y
,
 
c
o
r
e
.
c
o
l
l
e
g
e
s
 
|
 
S
t
i
t
c
h
 
s
i
d
e
-
b
y
-
s
i
d
e
 
&
 
F
o
r
c
e
 
R
L
S
 
r
e
p
o
r
t
s
 
i
n
 
d
o
c
s
/
c
a
d
m
/
c
a
d
m
-
0
1
/
 
|


|
 
C
A
D
M
-
0
2
 
|
 
C
o
l
l
e
g
e
 
U
s
e
r
 
M
a
n
a
g
e
m
e
n
t
 
|
 
D
e
m
o
-
v
e
r
i
f
i
e
d
 
|
 
R
E
P
O
R
T
E
D
 
|
 
S
e
r
v
i
c
e
 
:
8
1
0
8
 
(
/
a
p
i
/
v
1
/
c
a
d
m
/
0
2
/
*
:
 
/
o
v
e
r
v
i
e
w
,
 
/
u
s
e
r
s
,
 
/
i
n
v
i
t
e
,
 
/
d
e
a
c
t
i
v
a
t
e
,
 
/
r
e
a
c
t
i
v
a
t
e
,
 
/
a
c
t
i
o
n
,
 
/
h
i
s
t
o
r
y
)
;
 
U
I
 
/
c
o
l
l
e
g
e
/
u
s
e
r
s
/
*
;
 
t
a
b
l
e
s
 
c
a
d
m
0
2
.
u
s
e
r
s
,
 
c
a
d
m
0
2
.
h
i
s
t
o
r
y
,
 
i
a
m
.
u
s
e
r
_
p
r
o
f
i
l
e
s
,
 
i
a
m
.
r
o
l
e
_
a
s
s
i
g
n
m
e
n
t
s
 
|
 
7
 
p
a
r
t
i
a
l
 
s
t
o
r
i
e
s
 
b
l
o
c
k
e
d
 
o
n
 
A
c
a
d
e
m
i
c
 
M
o
d
u
l
e
s
 
D
-
0
2
/
R
0
8
 
s
e
e
d
 
|


|
 
C
A
D
M
-
0
3
 
|
 
C
o
l
l
e
g
e
 
R
o
l
e
s
 
&
 
A
c
c
e
s
s
 
|
 
D
e
m
o
-
v
e
r
i
f
i
e
d
 
|
 
R
E
P
O
R
T
E
D
 
|
 
S
e
r
v
i
c
e
 
:
8
1
0
9
 
(
/
a
p
i
/
v
1
/
c
a
d
m
/
0
3
/
*
:
 
/
o
v
e
r
v
i
e
w
,
 
/
c
a
t
a
l
o
g
u
e
,
 
/
a
s
s
i
g
n
m
e
n
t
s
,
 
/
r
e
q
u
e
s
t
s
,
 
/
a
p
p
r
o
v
a
l
s
,
 
/
d
e
l
e
g
a
t
i
o
n
s
,
 
/
a
u
d
i
t
,
 
/
e
f
f
e
c
t
i
v
e
)
;
 
U
I
 
/
c
o
l
l
e
g
e
/
a
c
c
e
s
s
/
*
;
 
t
a
b
l
e
s
 
c
a
d
m
0
3
.
*
,
 
i
a
m
.
r
o
l
e
_
a
s
s
i
g
n
m
e
n
t
s
,
 
a
u
d
i
t
.
e
v
e
n
t
s
 
|
 
4
1
 
D
e
m
o
-
v
e
r
i
f
i
e
d
 
/
 
1
 
T
e
s
t
-
v
e
r
i
f
i
e
d
 
(
U
S
-
0
2
8
)
;
 
R
e
l
e
a
s
e
 
2
 
i
t
e
m
s
 
i
n
 
C
A
R
R
Y
_
O
V
E
R
_
R
E
G
I
S
T
E
R
.
m
d
 
|


|
 
C
A
D
M
-
0
4
 
|
 
S
t
u
d
e
n
t
 
&
 
F
a
c
u
l
t
y
 
A
d
m
i
n
i
s
t
r
a
t
i
v
e
 
D
i
r
e
c
t
o
r
y
 
|
 
B
u
i
l
t
 
i
n
 
D
E
V
 
|
 
R
E
P
O
R
T
E
D
 
|
 
S
e
r
v
i
c
e
 
:
8
1
1
0
 
(
/
a
p
i
/
v
1
/
c
a
d
m
/
0
4
/
*
)
;
 
U
I
 
/
c
o
l
l
e
g
e
/
d
i
r
e
c
t
o
r
y
/
*
;
 
t
a
b
l
e
s
 
c
a
d
m
0
4
.
*
 
(
F
O
R
C
E
 
R
L
S
)
;
 
a
u
d
i
t
.
l
o
g
_
e
v
e
n
t
;
 
2
9
 
D
e
m
o
-
v
e
r
i
f
i
e
d
 
/
 
5
 
S
c
r
e
e
n
-
r
e
a
d
y
 
/
 
7
 
A
P
I
-
r
e
a
d
y
 
/
 
7
 
P
a
r
t
i
a
l
 
/
 
5
 
H
E
L
D
 
|
 
H
R
M
-
0
1
 
n
o
t
 
r
u
n
n
i
n
g
 
(
3
 
H
E
L
D
)
;
 
C
O
-
0
3
 
i
n
t
a
k
e
 
H
E
L
D
 
(
1
 
H
E
L
D
)
;
 
U
S
-
0
3
2
 
H
E
L
D
 
(
1
 
H
E
L
D
)
;
 
G
a
t
e
w
a
y
 
r
a
t
e
-
l
i
m
i
t
 
a
b
s
e
n
t
 
(
P
a
r
t
i
a
l
)
;
 
R
1
0
 
a
s
s
i
g
n
e
d
-
c
l
a
s
s
e
s
 
c
o
n
t
r
a
c
t
 
a
b
s
e
n
t
 
(
P
a
r
t
i
a
l
)
;
 
R
0
8
 
r
e
s
o
l
v
e
d
 
d
e
p
 
|


|
 
C
A
D
M
-
0
5
 
|
 
C
a
m
p
u
s
 
R
e
s
o
u
r
c
e
s
 
&
 
O
p
e
r
a
t
i
o
n
s
 
|
 
B
u
i
l
t
 
i
n
 
D
E
V
 
|
 
R
E
P
O
R
T
E
D
 
|
 
S
e
r
v
i
c
e
 
:
8
1
1
1
 
(
/
a
p
i
/
v
1
/
c
a
d
m
/
0
5
/
*
)
;
 
U
I
 
/
c
o
l
l
e
g
e
/
r
e
s
o
u
r
c
e
s
/
*
;
 
I
A
D
M
-
0
1
 
(
:
8
0
9
9
)
 
/
c
a
m
p
u
s
e
s
 
c
o
n
t
r
a
c
t
;
 
2
8
 
D
e
m
o
-
v
e
r
i
f
i
e
d
 
/
 
5
 
P
a
r
t
i
a
l
 
/
 
3
 
H
E
L
D
 
|
 
R
o
o
m
-
o
w
n
i
n
g
 
s
e
r
v
i
c
e
 
c
o
n
t
r
a
c
t
 
a
b
s
e
n
t
 
(
U
S
-
0
1
1
/
0
1
3
 
H
E
L
D
,
 
U
S
-
0
1
4
/
0
1
6
 
P
a
r
t
i
a
l
)
;
 
n
o
 
D
E
C
O
M
M
I
S
S
I
O
N
E
D
 
s
t
a
t
u
s
 
(
U
S
-
0
2
0
 
H
E
L
D
)
;
 
n
o
 
o
p
e
r
a
t
i
o
n
a
l
 
a
v
a
i
l
a
b
i
l
i
t
y
 
f
i
e
l
d
 
(
U
S
-
0
1
8
 
P
a
r
t
i
a
l
)
;
 
G
a
t
e
w
a
y
 
r
a
t
e
-
 
|


|
 
C
A
D
M
-
0
6
 
|
 
R
e
p
o
r
t
i
n
g
 
&
 
A
n
a
l
y
t
i
c
s
 
|
 
B
u
i
l
t
 
i
n
 
D
E
V
 
|
 
R
E
P
O
R
T
E
D
 
|
 
S
e
r
v
i
c
e
 
:
8
1
1
2
 
(
/
a
p
i
/
v
1
/
c
a
d
m
/
0
6
/
*
)
;
 
U
I
 
/
c
o
l
l
e
g
e
/
r
e
p
o
r
t
s
;
 
B
F
F
 
/
a
p
i
/
c
o
l
l
e
g
e
/
r
e
p
o
r
t
s
;
 
s
c
h
e
m
a
 
c
a
d
m
0
6
 
(
2
 
m
e
t
a
d
a
t
a
-
o
n
l
y
 
t
a
b
l
e
s
,
 
F
O
R
C
E
 
R
L
S
)
;
 
a
u
d
i
t
.
l
o
g
_
e
v
e
n
t
;
 
r
e
a
l
 
c
a
t
a
l
o
g
u
e
 
s
h
i
p
s
 
e
m
p
t
y
 
+
 
i
s
o
l
a
t
e
d
 
s
y
n
t
h
e
t
i
c
 
f
i
x
t
u
r
e
 
|
 
C
R
-
0
1
/
0
2
/
0
3
 
H
E
L
D
 
(
U
S
-
0
3
6
.
.
0
3
8
)
;
 
I
A
D
M
-
0
5
 
E
X
P
O
R
T
 
p
o
l
i
c
y
 
a
b
s
e
n
t
 
(
U
S
-
0
3
9
.
.
0
4
0
)
;
 
G
a
t
e
w
a
y
 
r
a
t
e
-
l
i
m
i
t
 
a
b
s
e
n
t
 
(
U
S
-
0
2
8
 
P
a
r
t
i
a
l
)
;
 
8
 
d
e
n
i
e
d
 
p
e
r
s
o
n
a
s
 
a
b
s
e
n
t
 
f
r
o
m
 
.
e
n
v
.
a
u
d
i
t
 
(
U
S
-
0
1
2
 
P
a
r
t
i
a
l
)
;
 
A
 
|


|
 
C
A
D
M
-
0
7
 
|
 
A
u
d
i
t
 
&
 
C
o
m
p
l
i
a
n
c
e
 
|
 
R
e
g
i
s
t
r
y
 
s
a
y
s
 
B
u
i
l
t
 
—
 
*
*
F
A
L
S
E
 
o
n
 
t
i
p
*
*
.
 
V
2
.
1
:
 
*
*
N
O
T
 
S
T
A
R
T
E
D
 
p
r
o
d
u
c
t
 
+
 
P
A
R
T
I
A
L
 
w
i
r
i
n
g
*
*
.
 
|
 
C
O
N
F
L
I
C
T
I
N
G
 
r
e
g
i
s
t
r
y
 
|
 
S
e
r
v
i
c
e
 
:
8
1
1
3
 
(
/
a
p
i
/
v
1
/
c
a
d
m
/
0
7
)
;
 
U
I
 
/
c
o
l
l
e
g
e
/
a
u
d
i
t
-
c
o
m
p
l
i
a
n
c
e
;
 
B
F
F
 
/
a
p
i
/
c
o
l
l
e
g
e
/
a
u
d
i
t
-
c
o
m
p
l
i
a
n
c
e
;
 
a
d
d
i
t
i
v
e
 
c
a
d
m
0
7
.
*
 
k
e
y
s
;
 
e
m
p
t
y
-
d
e
f
a
u
l
t
 
C
A
M
P
X
_
C
A
D
M
0
7
_
A
L
L
O
W
L
I
S
T
;
 
n
o
 
d
u
r
a
b
l
e
 
c
a
d
m
0
7
 
s
t
o
r
e
;
 
f
i
x
t
u
r
e
 
C
A
D
M
0
7
_
T
E
S
T
_
S
Y
N
T
H
E
T
I
C
_
*
;
 
C
C
 
|
 
U
S
-
0
3
1
.
.
0
3
7
 
+
 
U
S
-
0
2
8
 
H
E
L
D
;
 
B
l
u
e
p
r
i
n
t
 
V
1
.
1
/
C
h
a
n
g
e
-
l
o
g
 
f
i
l
e
s
 
N
O
T
 
F
O
U
N
D
;
 
G
a
t
e
w
a
y
 
l
i
m
i
t
e
r
 
c
a
r
r
y
-
o
v
e
r
;
 
m
i
s
s
i
n
g
 
D
E
V
 
p
e
r
s
o
n
a
s
 
f
o
r
 
s
o
m
e
 
d
e
n
i
a
l
s
 
|


|
 
C
A
D
M
-
0
8
 
|
 
I
n
t
e
g
r
a
t
i
o
n
 
&
 
D
a
t
a
 
S
y
n
c
 
|
 
B
u
i
l
t
 
i
n
 
D
E
V
 
(
f
i
r
s
t
 
r
e
a
l
 
i
n
t
e
g
r
a
t
i
o
n
 
l
i
v
e
 
i
n
 
n
o
n
-
p
r
o
d
)
 
|
 
R
E
P
O
R
T
E
D
 
|
 
S
e
r
v
i
c
e
 
:
8
1
1
4
 
(
/
a
p
i
/
v
1
/
c
a
d
m
/
0
8
)
;
 
U
I
 
/
c
o
l
l
e
g
e
/
i
n
t
e
g
r
a
t
i
o
n
s
;
 
R
E
A
L
_
F
L
O
W
S
 
O
N
 
i
n
 
n
o
n
-
p
r
o
d
 
s
t
a
r
t
_
s
t
a
c
k
 
/
 
O
F
F
 
c
o
d
e
-
d
e
f
a
u
l
t
;
 
h
i
s
t
o
r
y
S
a
v
e
 
O
N
 
n
o
n
-
p
r
o
d
;
 
a
l
l
o
w
l
i
s
t
 
R
0
4
,
R
0
5
 
n
o
n
-
p
r
o
d
;
 
f
i
r
s
t
 
r
e
a
l
 
i
n
t
e
g
r
a
t
i
o
n
 
A
C
D
0
1
_
C
O
U
R
S
E
_
C
A
T
A
L
O
G
U
E
_
I
M
P
O
 
|
 
S
t
o
r
y
 
c
l
a
s
s
e
s
:
 
D
e
m
o
-
v
e
r
i
f
i
e
d
 
1
3
 
/
 
A
P
I
-
r
e
a
d
y
 
3
9
 
/
 
P
a
r
t
i
a
l
 
4
 
/
 
H
E
L
D
 
7
;
 
r
e
m
a
i
n
i
n
g
 
o
w
n
e
r
:
 
r
a
t
e
/
b
u
r
s
t
 
c
o
n
f
i
r
m
,
 
r
e
t
e
n
t
i
o
n
,
 
s
c
a
n
n
e
r
 
f
o
r
 
f
i
l
e
 
t
y
p
e
s
,
 
s
e
c
r
e
t
 
f
a
c
i
l
i
t
y
,
 
e
x
p
o
r
t
 
p
a
t
h
,
 
R
B
A
C
 
m
a
t
r
 
|


|
 
C
A
D
M
-
0
9
 
|
 
C
o
l
l
e
g
e
 
O
p
e
r
a
t
i
o
n
s
 
M
o
d
u
l
e
 
0
9
 
(
u
n
a
s
s
i
g
n
e
d
)
 
|
 
N
o
t
 
s
t
a
r
t
e
d
 
E
m
p
t
y
/
u
n
a
s
s
i
g
n
e
d
 
—
 
*
*
N
O
T
 
S
T
A
R
T
E
D
*
*
 
(
V
E
R
I
F
I
E
D
)
.
 
|
 
R
E
P
O
R
T
E
D
 
|
 
N
o
 
s
e
r
v
i
c
e
 
/
 
f
r
o
n
t
e
n
d
 
/
 
s
t
o
r
y
 
C
S
V
 
i
n
 
r
e
p
o
 
|
 
N
o
t
 
s
t
a
r
t
e
d
 
|


|
 
S
T
M
-
0
1
 
|
 
S
t
u
d
e
n
t
 
C
o
r
e
 
P
r
o
f
i
l
e
 
&
 
R
e
g
i
s
t
r
y
 
|
 
D
e
m
o
-
v
e
r
i
f
i
e
d
 
|
 
R
E
P
O
R
T
E
D
 
|
 
S
e
r
v
i
c
e
 
:
8
0
9
3
 
(
/
a
p
i
/
v
1
/
s
t
u
d
e
n
t
s
/
*
)
;
 
U
I
 
/
c
o
l
l
e
g
e
/
s
t
u
d
e
n
t
s
,
 
/
s
t
u
d
e
n
t
;
 
t
a
b
l
e
s
 
s
t
u
.
s
t
u
d
e
n
t
s
,
 
c
o
r
e
.
p
e
r
s
o
n
s
,
 
c
o
r
e
.
a
d
d
r
e
s
s
e
s
,
 
c
o
r
e
.
p
e
r
s
o
n
_
i
d
e
n
t
i
f
i
e
r
s
 
|
 
S
h
a
r
e
d
 
h
o
s
t
 
f
o
r
 
S
T
M
-
0
7
.
.
1
0
 
e
n
d
p
o
i
n
t
s
 
|


|
 
S
T
M
-
0
2
 
|
 
A
d
m
i
s
s
i
o
n
s
 
&
 
A
p
p
l
i
c
a
t
i
o
n
 
M
a
n
a
g
e
m
e
n
t
 
|
 
B
u
i
l
t
 
i
n
 
D
E
V
 
|
 
R
E
P
O
R
T
E
D
 
|
 
S
e
r
v
i
c
e
 
:
8
0
9
4
 
(
/
a
p
i
/
v
1
/
a
d
m
i
s
s
i
o
n
s
/
*
,
 
/
a
p
i
/
v
1
/
a
p
p
l
i
c
a
t
i
o
n
s
/
*
)
;
 
U
I
 
/
c
o
l
l
e
g
e
/
a
d
m
i
s
s
i
o
n
s
/
*
,
 
/
s
t
u
d
e
n
t
/
a
d
m
i
s
s
i
o
n
s
;
 
t
a
b
l
e
s
 
s
t
u
.
a
p
p
l
i
c
a
t
i
o
n
s
,
 
s
t
u
.
a
d
m
i
s
s
i
o
n
_
i
n
t
a
k
e
s
,
 
s
t
u
.
a
d
m
i
s
s
i
o
n
_
o
f
f
e
r
s
,
 
s
t
u
.
a
d
m
i
s
s
i
o
n
_
d
e
c
i
s
i
o
n
s
 
|
 
N
o
t
 
i
n
c
l
u
d
e
d
 
i
n
 
s
t
a
r
t
_
s
t
a
c
k
.
p
s
1
 
d
e
f
a
u
l
t
 
s
t
a
r
t
u
p
 
|


|
 
S
T
M
-
0
3
 
|
 
S
t
u
d
e
n
t
 
E
n
r
o
l
m
e
n
t
 
&
 
R
e
g
i
s
t
r
a
t
i
o
n
 
|
 
D
e
m
o
-
v
e
r
i
f
i
e
d
 
|
 
R
E
P
O
R
T
E
D
 
|
 
S
e
r
v
i
c
e
 
:
8
0
9
5
 
(
/
a
p
i
/
v
1
/
e
n
r
o
l
l
m
e
n
t
/
*
)
;
 
U
I
 
/
c
o
l
l
e
g
e
/
e
n
r
o
l
l
m
e
n
t
,
 
/
s
t
u
d
e
n
t
/
e
n
r
o
l
l
m
e
n
t
;
 
t
a
b
l
e
s
 
s
t
u
.
e
n
r
o
l
m
e
n
t
s
,
 
s
t
u
.
e
n
r
o
l
m
e
n
t
_
c
o
u
r
s
e
s
,
 
s
t
u
.
e
n
r
o
l
m
e
n
t
_
s
e
c
t
i
o
n
s
,
 
s
t
u
.
s
e
c
t
i
o
n
_
w
a
i
t
l
i
s
t
 
|
 
N
o
t
 
i
n
c
l
u
d
e
d
 
i
n
 
s
t
a
r
t
_
s
t
a
c
k
.
p
s
1
 
d
e
f
a
u
l
t
 
s
t
a
r
t
u
p
 
|


|
 
S
T
M
-
0
4
 
|
 
S
t
u
d
e
n
t
 
L
i
f
e
c
y
c
l
e
 
M
a
n
a
g
e
m
e
n
t
 
|
 
D
e
m
o
-
v
e
r
i
f
i
e
d
 
|
 
R
E
P
O
R
T
E
D
 
|
 
S
e
r
v
i
c
e
 
:
8
0
9
6
 
(
/
a
p
i
/
v
1
/
l
i
f
e
c
y
c
l
e
/
*
)
;
 
U
I
 
/
c
o
l
l
e
g
e
/
l
i
f
e
c
y
c
l
e
,
 
/
f
a
c
u
l
t
y
/
a
d
v
i
s
e
e
s
,
 
/
s
t
u
d
e
n
t
/
l
i
f
e
c
y
c
l
e
;
 
t
a
b
l
e
s
 
s
t
u
.
l
i
f
e
c
y
c
l
e
_
s
t
a
t
u
s
,
 
s
t
u
.
l
i
f
e
c
y
c
l
e
_
h
i
s
t
o
r
y
,
 
s
t
u
.
l
i
f
e
c
y
c
l
e
_
r
e
q
u
e
s
t
s
,
 
s
t
u
.
g
r
a
d
u
a
t
i
o
n
_
r
e
c
o
r
d
s
 
|
 
N
o
n
e
 
n
o
t
e
d
 
i
n
 
c
o
d
e
 
s
c
a
n
 
|


|
 
S
T
M
-
0
5
 
|
 
G
u
a
r
d
i
a
n
 
&
 
R
e
l
a
t
i
o
n
s
h
i
p
s
 
|
 
D
e
m
o
-
v
e
r
i
f
i
e
d
 
|
 
R
E
P
O
R
T
E
D
 
|
 
S
e
r
v
i
c
e
 
:
8
0
9
7
 
(
/
a
p
i
/
v
1
/
g
u
a
r
d
i
a
n
s
/
*
)
;
 
U
I
 
/
c
o
l
l
e
g
e
/
g
u
a
r
d
i
a
n
s
,
 
/
g
u
a
r
d
i
a
n
/
l
i
n
k
e
d
-
v
i
e
w
s
,
 
/
s
t
u
d
e
n
t
/
g
u
a
r
d
i
a
n
s
;
 
t
a
b
l
e
s
 
s
t
u
.
g
u
a
r
d
i
a
n
s
h
i
p
s
,
 
c
o
r
e
.
p
e
r
s
o
n
_
e
m
e
r
g
e
n
c
y
_
c
o
n
t
a
c
t
s
 
|
 
N
o
t
 
i
n
c
l
u
d
e
d
 
i
n
 
s
t
a
r
t
_
s
t
a
c
k
.
p
s
1
 
d
e
f
a
u
l
t
 
s
t
a
r
t
u
p
 
|


|
 
S
T
M
-
0
6
 
|
 
S
t
u
d
e
n
t
 
D
o
c
u
m
e
n
t
s
 
|
 
D
e
m
o
-
v
e
r
i
f
i
e
d
 
|
 
R
E
P
O
R
T
E
D
 
|
 
S
e
r
v
i
c
e
 
:
8
0
9
8
 
(
/
a
p
i
/
v
1
/
d
o
c
u
m
e
n
t
s
/
*
)
;
 
U
I
 
/
c
o
l
l
e
g
e
/
d
o
c
u
m
e
n
t
s
,
 
/
s
t
u
d
e
n
t
/
d
o
c
u
m
e
n
t
s
;
 
t
a
b
l
e
s
 
s
t
u
.
d
o
c
u
m
e
n
t
_
*
 
|
 
N
o
n
e
 
n
o
t
e
d
 
i
n
 
c
o
d
e
 
s
c
a
n
 
|


|
 
S
T
M
-
0
7
 
|
 
S
t
u
d
e
n
t
 
A
c
c
o
u
n
t
 
P
r
o
v
i
s
i
o
n
i
n
g
 
|
 
B
u
i
l
t
 
i
n
 
D
E
V
 
|
 
R
E
P
O
R
T
E
D
 
|
 
H
o
s
t
e
d
 
i
n
 
s
t
u
d
e
n
t
-
s
e
r
v
i
c
e
 
:
8
0
9
3
 
(
/
a
p
i
/
v
1
/
s
t
u
d
e
n
t
s
/
a
c
c
o
u
n
t
-
r
o
l
e
-
a
u
d
i
t
)
;
 
U
I
 
/
c
o
l
l
e
g
e
/
a
c
c
o
u
n
t
-
p
r
o
v
i
s
i
o
n
i
n
g
;
 
t
a
b
l
e
 
s
t
u
.
a
c
c
o
u
n
t
_
p
r
o
v
i
s
i
o
n
i
n
g
_
r
e
q
u
e
s
t
s
 
|
 
S
h
a
r
e
d
 
i
n
s
i
d
e
 
s
t
u
d
e
n
t
-
s
e
r
v
i
c
e
 
|


|
 
S
T
M
-
0
8
 
|
 
S
t
u
d
e
n
t
 
A
c
a
d
e
m
i
c
 
H
i
s
t
o
r
y
 
|
 
B
u
i
l
t
 
i
n
 
D
E
V
 
|
 
R
E
P
O
R
T
E
D
 
|
 
H
o
s
t
e
d
 
i
n
 
s
t
u
d
e
n
t
-
s
e
r
v
i
c
e
 
:
8
0
9
3
;
 
t
a
b
l
e
s
 
s
t
u
.
s
t
u
d
e
n
t
s
,
 
a
c
d
.
b
a
t
c
h
_
s
t
u
d
e
n
t
s
 
|
 
S
h
a
r
e
d
 
i
n
s
i
d
e
 
s
t
u
d
e
n
t
-
s
e
r
v
i
c
e
 
|


|
 
S
T
M
-
0
9
 
|
 
S
t
u
d
e
n
t
 
S
e
r
v
i
c
e
 
R
e
q
u
e
s
t
s
 
|
 
B
u
i
l
t
 
i
n
 
D
E
V
 
|
 
R
E
P
O
R
T
E
D
 
|
 
H
o
s
t
e
d
 
i
n
 
s
t
u
d
e
n
t
-
s
e
r
v
i
c
e
 
:
8
0
9
3
;
 
U
I
 
/
s
t
u
d
e
n
t
/
c
o
r
r
e
c
t
i
o
n
s
 
|
 
S
h
a
r
e
d
 
i
n
s
i
d
e
 
s
t
u
d
e
n
t
-
s
e
r
v
i
c
e
 
|


|
 
S
T
M
-
1
0
 
|
 
S
t
u
d
e
n
t
 
P
o
r
t
a
l
 
&
 
E
x
p
e
r
i
e
n
c
e
 
|
 
D
e
m
o
-
v
e
r
i
f
i
e
d
 
|
 
R
E
P
O
R
T
E
D
 
|
 
H
o
s
t
e
d
 
i
n
 
s
t
u
d
e
n
t
-
s
e
r
v
i
c
e
 
:
8
0
9
3
;
 
U
I
 
/
s
t
u
d
e
n
t
,
 
/
s
t
u
d
e
n
t
/
a
d
d
r
e
s
s
,
 
/
s
t
u
d
e
n
t
/
t
i
m
e
t
a
b
l
e
;
 
t
a
b
l
e
 
s
t
u
.
s
t
u
d
e
n
t
_
p
o
r
t
a
l
_
p
r
e
f
e
r
e
n
c
e
s
 
|
 
S
h
a
r
e
d
 
i
n
s
i
d
e
 
s
t
u
d
e
n
t
-
s
e
r
v
i
c
e
 
|


|
 
A
C
D
-
0
1
 
|
 
C
o
u
r
s
e
 
M
a
n
a
g
e
m
e
n
t
 
|
 
B
u
i
l
t
 
i
n
 
D
E
V
 
(
b
u
l
k
-
i
m
p
o
r
t
 
c
o
n
t
r
a
c
t
 
p
u
b
l
i
s
h
e
d
;
 
C
A
D
M
-
0
8
 
c
o
n
s
u
m
e
r
 
l
i
v
e
 
n
o
n
-
p
r
o
d
)
 
|
 
R
E
P
O
R
T
E
D
 
|
 
S
e
r
v
i
c
e
 
:
8
0
8
3
;
 
b
u
l
k
 
v
a
l
i
d
a
t
e
 
P
O
S
T
 
/
a
p
i
/
v
1
/
c
o
u
r
s
e
s
/
b
u
l
k
/
v
a
l
i
d
a
t
e
 
+
 
c
o
m
m
i
t
 
P
O
S
T
 
/
a
p
i
/
v
1
/
c
o
u
r
s
e
s
/
b
u
l
k
/
i
m
p
o
r
t
;
 
O
p
e
n
A
P
I
 
p
u
b
l
i
s
h
e
d
;
 
G
a
t
e
w
a
y
 
e
x
p
l
i
c
i
t
 
r
o
u
t
e
s
;
 
a
c
d
0
3
.
w
r
i
t
e
 
g
a
t
e
;
 
I
d
e
m
p
o
t
e
n
c
y
-
K
e
y
;
 
s
h
a
r
e
d
 
a
u
d
i
t
 
C
O
U
R
S
E
_
B
U
L
K
_
I
M
P
O
R
T
;
 
D
 
|
 
G
a
t
e
w
a
y
 
r
a
t
e
-
l
i
m
i
t
 
g
r
o
u
p
 
a
c
d
0
1
-
b
u
l
k
 
b
u
i
l
t
/
v
e
r
i
f
i
e
d
 
i
n
 
D
E
V
;
 
C
A
D
M
-
0
8
 
c
o
u
r
s
e
-
i
m
p
o
r
t
 
a
d
a
p
t
e
r
 
l
i
v
e
 
i
n
 
n
o
n
-
p
r
o
d
 
(
P
r
o
m
p
t
 
7
)
;
 
m
a
x
R
o
w
s
/
m
a
x
B
o
d
y
B
y
t
e
s
 
a
g
e
n
t
 
d
e
f
a
u
l
t
s
 
p
e
n
d
i
n
g
 
o
w
n
e
r
;
 
R
0
4
 
l
a
c
k
s
 
a
 
|


|
 
A
C
D
-
0
2
 
|
 
C
u
r
r
i
c
u
l
u
m
 
M
a
n
a
g
e
m
e
n
t
 
|
 
B
u
i
l
t
 
i
n
 
D
E
V
 
*
*
C
O
N
F
L
I
C
T
I
N
G
 
g
a
p
 
t
e
x
t
:
*
*
 
r
e
g
i
s
t
r
y
 
s
a
y
s
 
n
o
 
`
/
c
o
l
l
e
g
e
/
c
u
r
r
i
c
u
l
a
`
 
U
I
,
 
b
u
t
 
`
p
a
g
e
.
t
s
x
`
 
*
*
E
X
I
S
T
S
*
*
 
o
n
 
J
A
V
A
 
t
i
p
 
(
V
E
R
I
F
I
E
D
)
.
 
|
 
R
E
P
O
R
T
E
D
 
|
 
S
e
r
v
i
c
e
 
:
8
0
8
4
;
 
U
I
 
`
/
c
o
l
l
e
g
e
/
c
u
r
r
i
c
u
l
a
`
 
(
V
E
R
I
F
I
E
D
)
 
|
 
R
e
g
i
s
t
r
y
 
g
a
p
 
r
o
w
 
s
t
a
l
e
;
 
o
p
s
 
d
e
p
t
h
 
N
O
T
 
V
E
R
I
F
I
E
D
 
|


|
 
A
C
D
-
0
3
 
|
 
S
u
b
j
e
c
t
 
M
a
n
a
g
e
m
e
n
t
 
|
 
B
u
i
l
t
 
i
n
 
D
E
V
 
*
*
C
O
N
F
L
I
C
T
I
N
G
:
*
*
 
r
e
g
i
s
t
r
y
 
“
n
o
 
`
/
c
o
l
l
e
g
e
/
s
u
b
j
e
c
t
s
`
”
 
v
s
 
p
a
g
e
 
*
*
E
X
I
S
T
S
*
*
 
(
V
E
R
I
F
I
E
D
)
.
 
|
 
R
E
P
O
R
T
E
D
 
|
 
S
e
r
v
i
c
e
 
:
8
0
8
5
;
 
U
I
 
`
/
c
o
l
l
e
g
e
/
s
u
b
j
e
c
t
s
`
 
(
V
E
R
I
F
I
E
D
)
 
|
 
R
e
g
i
s
t
r
y
 
g
a
p
 
r
o
w
 
s
t
a
l
e
 
|


|
 
A
C
D
-
0
4
 
|
 
B
a
t
c
h
 
M
a
n
a
g
e
m
e
n
t
 
|
 
B
u
i
l
t
 
i
n
 
D
E
V
 
|
 
R
E
P
O
R
T
E
D
 
|
 
S
e
r
v
i
c
e
 
:
8
0
8
6
;
 
U
I
 
`
/
c
o
l
l
e
g
e
/
b
a
t
c
h
e
s
`
 
|
 
N
o
n
e
 
n
o
t
e
d
 
i
n
 
c
o
d
e
 
s
c
a
n
 
|


|
 
A
C
D
-
0
5
 
|
 
T
i
m
e
t
a
b
l
e
 
M
a
n
a
g
e
m
e
n
t
 
|
 
B
u
i
l
t
 
i
n
 
D
E
V
 
|
 
R
E
P
O
R
T
E
D
 
|
 
S
e
r
v
i
c
e
 
:
8
0
8
7
;
 
U
I
 
c
o
l
l
e
g
e
/
f
a
c
u
l
t
y
/
s
t
u
d
e
n
t
 
t
i
m
e
t
a
b
l
e
 
|
 
N
o
n
e
 
n
o
t
e
d
 
i
n
 
c
o
d
e
 
s
c
a
n
 
|


|
 
A
C
D
-
0
6
 
|
 
A
t
t
e
n
d
a
n
c
e
 
M
a
n
a
g
e
m
e
n
t
 
|
 
B
u
i
l
t
 
i
n
 
D
E
V
 
|
 
R
E
P
O
R
T
E
D
 
|
 
S
e
r
v
i
c
e
 
:
8
0
8
8
;
 
U
I
 
c
o
l
l
e
g
e
/
f
a
c
u
l
t
y
 
a
t
t
e
n
d
a
n
c
e
 
|
 
R
e
s
i
d
u
a
l
 
r
e
p
o
r
t
 
`
@
/
l
i
b
/
d
b
`
 
P
A
R
T
I
A
L
 
|


|
 
A
C
D
-
0
7
 
|
 
A
c
a
d
e
m
i
c
 
C
a
l
e
n
d
a
r
 
|
 
B
u
i
l
t
 
i
n
 
D
E
V
 
*
*
C
O
N
F
L
I
C
T
I
N
G
:
*
*
 
r
e
g
i
s
t
r
y
 
“
n
o
 
c
a
l
e
n
d
a
r
s
 
U
I
”
;
 
J
A
V
A
 
h
a
s
 
`
/
c
o
l
l
e
g
e
/
a
c
a
d
e
m
i
c
-
c
a
l
e
n
d
a
r
`
 
(
V
E
R
I
F
I
E
D
)
.
 
|
 
R
E
P
O
R
T
E
D
 
|
 
S
e
r
v
i
c
e
 
:
8
0
8
9
;
 
U
I
 
`
/
c
o
l
l
e
g
e
/
a
c
a
d
e
m
i
c
-
c
a
l
e
n
d
a
r
`
 
|
 
R
e
g
i
s
t
r
y
 
g
a
p
 
n
a
m
i
n
g
 
m
i
s
m
a
t
c
h
 
|


|
 
A
C
D
-
0
8
 
|
 
L
e
a
r
n
i
n
g
 
R
e
s
o
u
r
c
e
s
 
|
 
B
u
i
l
t
 
i
n
 
D
E
V
 
*
*
C
O
N
F
L
I
C
T
I
N
G
:
*
*
 
r
e
g
i
s
t
r
y
 
“
n
o
 
`
/
c
o
l
l
e
g
e
/
r
e
s
o
u
r
c
e
s
`
”
 
c
o
n
f
l
a
t
e
s
 
C
A
D
M
-
0
5
;
 
A
C
D
-
0
8
 
U
I
 
i
s
 
`
/
c
o
l
l
e
g
e
/
l
e
a
r
n
i
n
g
-
r
e
s
o
u
r
c
e
s
`
 
(
V
E
R
I
F
I
E
D
)
.
 
|
 
R
E
P
O
R
T
E
D
 
|
 
S
e
r
v
i
c
e
 
:
8
0
9
0
;
 
U
I
 
`
/
c
o
l
l
e
g
e
/
l
e
a
r
n
i
n
g
-
r
e
s
o
u
r
c
e
s
`
 
|
 
D
o
 
n
o
t
 
c
o
n
f
u
s
e
 
w
i
t
h
 
C
A
D
M
-
0
5
 
`
/
c
o
l
l
e
g
e
/
r
e
s
o
u
r
c
e
s
`
 
|


|
 
A
C
D
-
0
9
 
|
 
A
s
s
e
s
s
m
e
n
t
 
M
a
p
p
i
n
g
 
|
 
B
u
i
l
t
 
i
n
 
D
E
V
 
*
*
C
O
N
F
L
I
C
T
I
N
G
:
*
*
 
r
e
g
i
s
t
r
y
 
“
n
o
 
`
/
c
o
l
l
e
g
e
/
a
s
s
e
s
s
m
e
n
t
s
`
”
 
v
s
 
p
a
g
e
 
*
*
E
X
I
S
T
S
*
*
 
(
V
E
R
I
F
I
E
D
)
.
 
|
 
R
E
P
O
R
T
E
D
 
|
 
S
e
r
v
i
c
e
 
:
8
0
9
1
;
 
U
I
 
`
/
c
o
l
l
e
g
e
/
a
s
s
e
s
s
m
e
n
t
s
`
 
|
 
R
e
g
i
s
t
r
y
 
g
a
p
 
r
o
w
 
s
t
a
l
e
 
|


|
 
A
C
D
-
1
0
 
|
 
A
c
a
d
e
m
i
c
 
R
e
p
o
r
t
i
n
g
 
&
 
A
n
a
l
y
t
i
c
s
 
|
 
B
u
i
l
t
 
i
n
 
D
E
V
 
|
 
R
E
P
O
R
T
E
D
 
|
 
S
e
r
v
i
c
e
 
:
8
0
9
2
 
(
/
a
p
i
/
v
1
/
a
n
a
l
y
t
i
c
s
/
*
,
 
/
a
p
i
/
v
1
/
d
a
s
h
b
o
a
r
d
s
,
 
/
a
p
i
/
v
1
/
k
p
i
s
,
 
/
a
p
i
/
v
1
/
r
e
p
o
r
t
s
)
;
 
t
a
b
l
e
s
 
a
c
d
.
*
,
 
s
t
u
.
s
t
u
d
e
n
t
s
 
|
 
N
o
n
e
 
n
o
t
e
d
 
i
n
 
c
o
d
e
 
s
c
a
n
 
|


|
 
A
D
M
-
0
1
 
|
 
I
n
s
t
i
t
u
t
e
 
A
d
m
i
n
 
(
L
e
g
a
c
y
/
S
h
a
r
e
d
 
I
A
M
)
 
|
 
B
u
i
l
t
 
i
n
 
D
E
V
 
|
 
R
E
P
O
R
T
E
D
 
|
 
S
e
r
v
i
c
e
 
:
8
0
8
1
 
(
/
a
p
i
/
v
1
/
a
d
m
i
n
/
*
,
 
/
a
p
i
/
v
1
/
u
s
e
r
/
*
)
;
 
t
a
b
l
e
s
 
i
a
m
.
*
,
 
p
l
a
t
.
*
,
 
c
o
r
e
.
*
 
|
 
B
e
i
n
g
 
r
e
t
i
r
e
d
 
p
e
r
-
d
o
m
a
i
n
 
(
I
A
D
M
-
0
2
/
0
4
 
r
o
u
t
e
s
 
r
e
t
u
r
n
 
4
1
0
 
G
o
n
e
)
 
|


|
 
A
D
M
-
0
2
 
|
 
C
o
l
l
e
g
e
 
A
d
m
i
n
 
(
L
e
g
a
c
y
)
 
|
 
B
u
i
l
t
 
i
n
 
D
E
V
 
|
 
R
E
P
O
R
T
E
D
 
|
 
S
e
r
v
i
c
e
 
:
8
0
8
2
 
(
/
a
p
i
/
v
1
/
c
o
l
l
e
g
e
-
a
d
m
i
n
/
*
)
;
 
U
I
 
/
c
o
l
l
e
g
e
/
d
e
p
a
r
t
m
e
n
t
s
,
 
/
c
o
l
l
e
g
e
/
f
a
c
u
l
t
y
 
|
 
*
*
N
o
t
 
l
a
u
n
c
h
e
d
 
b
y
 
`
s
t
a
r
t
_
s
t
a
c
k
.
p
s
1
`
*
*
 
(
g
a
t
e
w
a
y
 
s
t
i
l
l
 
r
o
u
t
e
s
)
;
 
c
o
e
x
i
s
t
s
 
w
i
t
h
 
C
A
D
M
-
0
1
.
.
0
3
 
|


|
 
A
P
I
-
G
A
T
E
W
A
Y
 
|
 
A
P
I
 
G
a
t
e
w
a
y
 
|
 
B
u
i
l
t
 
i
n
 
D
E
V
 
(
d
a
t
a
-
m
o
v
e
m
e
n
t
 
r
a
t
e
 
l
i
m
i
t
e
r
 
v
e
r
i
f
i
e
d
)
 
|
 
R
E
P
O
R
T
E
D
 
|
 
S
e
r
v
i
c
e
 
:
8
0
8
0
;
 
J
W
T
+
H
M
A
C
;
 
t
o
k
e
n
-
b
u
c
k
e
t
 
l
i
m
i
t
e
r
 
a
f
t
e
r
 
a
u
t
h
;
 
g
r
o
u
p
s
 
a
c
d
0
1
-
b
u
l
k
 
c
a
d
m
0
8
-
i
m
p
o
r
t
 
c
a
d
m
0
8
-
e
x
p
o
r
t
 
c
a
d
m
0
8
-
c
o
n
n
e
c
t
i
o
n
-
t
e
s
t
 
(
d
a
t
a
-
m
o
v
e
m
e
n
t
 
f
a
i
l
-
c
l
o
s
e
d
)
 
+
 
l
e
g
a
c
y
 
c
a
d
m
0
1
-
0
8
 
d
e
s
k
;
 
p
e
r
-
i
n
s
t
a
n
c
e
 
m
e
m
o
r
y
 
s
t
o
r
e
 
|
 
P
e
r
-
i
n
s
t
a
n
c
e
 
o
n
l
y
 
(
n
o
 
s
h
a
r
e
d
 
s
t
o
r
e
)
;
 
o
w
n
e
r
 
c
o
n
f
i
r
m
 
o
f
 
r
a
t
e
/
b
u
r
s
t
 
d
e
f
a
u
l
t
s
;
 
C
A
D
M
-
0
8
 
R
E
A
L
_
F
L
O
W
S
 
o
n
 
i
n
 
n
o
n
-
p
r
o
d
 
a
f
t
e
r
 
l
i
m
i
t
e
r
 
v
e
r
i
f
y
;
 
2
 
p
r
e
-
e
x
i
s
t
i
n
g
 
G
a
t
e
w
a
y
 
s
u
i
t
e
 
f
a
i
l
s
 
u
n
r
e
l
a
t
e
d
 
|


|
 
A
I
-
0
1
 
|
 
A
I
 
S
e
r
v
i
c
e
 
|
 
N
o
t
 
s
t
a
r
t
e
d
 
E
m
p
t
y
/
u
n
a
s
s
i
g
n
e
d
 
—
 
*
*
N
O
T
 
S
T
A
R
T
E
D
*
*
 
(
V
E
R
I
F
I
E
D
)
.
 
|
 
R
E
P
O
R
T
E
D
 
|
 
E
m
p
t
y
 
s
e
r
v
i
c
e
 
d
i
r
e
c
t
o
r
y
 
(
0
 
J
a
v
a
 
f
i
l
e
s
)
 
|
 
N
o
t
 
s
t
a
r
t
e
d
 
|


|
 
C
O
M
M
-
0
1
 
|
 
N
o
t
i
f
i
c
a
t
i
o
n
 
S
e
r
v
i
c
e
 
|
 
N
o
t
 
s
t
a
r
t
e
d
 
E
m
p
t
y
/
u
n
a
s
s
i
g
n
e
d
 
—
 
*
*
N
O
T
 
S
T
A
R
T
E
D
*
*
 
(
V
E
R
I
F
I
E
D
)
.
 
|
 
R
E
P
O
R
T
E
D
 
|
 
E
m
p
t
y
 
s
e
r
v
i
c
e
 
d
i
r
e
c
t
o
r
y
 
(
0
 
J
a
v
a
 
f
i
l
e
s
)
 
|
 
N
o
t
 
s
t
a
r
t
e
d
 
|


|
 
E
X
A
M
-
0
1
 
|
 
E
x
a
m
i
n
a
t
i
o
n
 
S
e
r
v
i
c
e
 
|
 
N
o
t
 
s
t
a
r
t
e
d
 
E
m
p
t
y
/
u
n
a
s
s
i
g
n
e
d
 
—
 
*
*
N
O
T
 
S
T
A
R
T
E
D
*
*
 
(
V
E
R
I
F
I
E
D
)
.
 
|
 
R
E
P
O
R
T
E
D
 
|
 
E
m
p
t
y
 
s
e
r
v
i
c
e
 
d
i
r
e
c
t
o
r
y
 
(
0
 
J
a
v
a
 
f
i
l
e
s
)
 
|
 
N
o
t
 
s
t
a
r
t
e
d
 
|


|
 
F
A
C
-
0
1
 
|
 
F
a
c
u
l
t
y
 
S
e
r
v
i
c
e
 
|
 
N
o
t
 
s
t
a
r
t
e
d
 
E
m
p
t
y
/
u
n
a
s
s
i
g
n
e
d
 
—
 
*
*
N
O
T
 
S
T
A
R
T
E
D
*
*
 
(
V
E
R
I
F
I
E
D
)
.
 
|
 
R
E
P
O
R
T
E
D
 
|
 
E
m
p
t
y
 
s
e
r
v
i
c
e
 
d
i
r
e
c
t
o
r
y
 
(
0
 
J
a
v
a
 
f
i
l
e
s
)
 
|
 
N
o
t
 
s
t
a
r
t
e
d
 
|


|
 
I
D
N
-
0
1
 
|
 
I
d
e
n
t
i
t
y
 
S
e
r
v
i
c
e
 
(
L
e
g
a
c
y
 
p
l
a
c
e
h
o
l
d
e
r
)
 
|
 
N
o
t
 
s
t
a
r
t
e
d
 
E
m
p
t
y
/
u
n
a
s
s
i
g
n
e
d
 
—
 
*
*
N
O
T
 
S
T
A
R
T
E
D
*
*
 
(
V
E
R
I
F
I
E
D
)
.
 
|
 
R
E
P
O
R
T
E
D
 
|
 
E
m
p
t
y
 
s
e
r
v
i
c
e
 
d
i
r
e
c
t
o
r
y
 
(
0
 
J
a
v
a
 
f
i
l
e
s
)
 
|
 
N
o
t
 
s
t
a
r
t
e
d
 
|





## Domains beyond registry

| Area | Spec/schema | Runtime | Notes |
| --- | --- | --- | --- |
| FIN / EXM / HRM / CAM / OBE | Schemas in Scripts_V3.0 | NOT STARTED services | Schema ≠ implemented |
| LMS | ACD-08 learning-resource-service | Built DEV REPORTED | Not full LMS suite |
| AI / Intelligence | Placeholder / contracts | NOT STARTED / NOT VERIFIED live | |
| Mobile | Requirement | `mobile-app/.gitkeep` | NOT STARTED |
| Shared audit | audit schema + writers | PARTIAL REPORTED | |
| Logger | `logger/` lib | Present VERIFIED | |
| Platform Spring stubs | `platform/*` | `.gitkeep` only | NOT STARTED |

## Family readiness (summary)

| Family | FE | BE | API | DB | Demo | Prod |
| --- | --- | --- | --- | --- | --- | --- |
| IADM-01…08 | VERIFIED routes | VERIFIED apps | Gateway VERIFIED | Migrations REPORTED | REPORTED | NOT READY |
| CADM-01…06,08 | VERIFIED | VERIFIED | VERIFIED | Migrations | REPORTED | NOT READY |
| CADM-07 | NOT STARTED | NOT STARTED | Route only | NOT STARTED | NOT FOUND | NOT READY |
| STM-01…10 | VERIFIED | Apps VERIFIED; 02/03/05 not in start_stack | Gateway | Migrations | REPORTED | NOT READY |
| ACD-01…10 | VERIFIED pages | VERIFIED | Gateway | ACD tables | REPORTED | NOT READY |
| FIN/EXM/HRM/CAM | — | NOT STARTED | — | Schema only | — | NOT READY |

---

## V2.2 Update — HRMS Wave (`HRM-01` through `HRM-04`, 2026-12-10)

| Code | Name | Registry Status | Port & Prefix | Registry Commits | Maven & TS Verification | Runtime / Headed Evidence | Reconciled User Stories |
|---|---|---|---|---|---|---|---|
| **HRM-01** | Employee Information | Built in DEV | `:8115` (`/api/v1/hrm/01/*`) | Pre: `3bb76ef3`, Post: `2d855726`, Final: `b65af040` | `9/9` Maven (`8` unit/sec + `1` live DEV RLS/SoD), `tsc=0` | `RESTART_PROOF.json`, `8/8` headed `RESULTS.json` (`1440x900`), Stitch `2415155082611659132` | **65** (`14` Demo-verified / `47` API-ready / `4` HELD) |
| **HRM-02** | Leave Management | Built (DEV Verified) | `:8116` (`/api/v1/hrm/02/*`) | Pre: `d4de1d33`, Post: `ea6b22f5`, Test-pass: `c011b407` / `af60d1aa` | `15/15` Maven (`8+1+2+4`) + `15/15` `GatewayRateLimiterTest`, `tsc=0` | `RESTART_PROOF.json`, `8/8` + `6/6` click-through `CLICK_RESULTS.json`, Stitch `10088125188926156681` | **78** (`15` Demo-verified / `58` API-ready / `0` Built-untested / `5` HELD) |
| **HRM-03** | Attendance Management | Built (DEV Verified) w/ carry-over | `:8117` (`/api/v1/hrm/03/*`) | Pre: `c62d1d8a`, Post: `a27b0163`, Corr: `e7df449f` / `f236d4b4` | `14/14` Maven (`10+1+1+2`) + `15/15` `GatewayRateLimiterTest`, `tsc=0` | `RESTART_PROOF.json`, `8/8` headed `RESULTS.json` + `click_01_faculty_regularization`, Stitch `334720232683809107` | **81** (`13` Demo-verified / `54` API-ready / `9` Partial / `5` HELD) |
| **HRM-04** | Performance Management | Built (DEV Verified) | `:8118` (`/api/v1/hrm/04/*`) | Pre: `93cee85c`, Post: `c602f5ef` | `8/8` Maven (`7+1` live DEV RLS/SoD/workflow) + `58/58` `campx-logger`, `tsc=0` | `RESTART_PROOF.json`, `8/8` headed `RESULTS.json` (`1440x900`), Stitch `882646247858708107` | **68** (`12` Demo-verified / `52` API-ready / `4` HELD) |
| **HRM-05 – HRM-09** | Payroll Fixation, Recruitment, Exit, Analytics, Training | Not started | `:8119+` (queued) | — | — | — | Queued after V2.2 |
