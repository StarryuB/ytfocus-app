# word-boundary-apostrophe-model results

Real injection.js: exit 0, `OK 19 cases`

Mutant (apostrophe added to LN_RE, python replace on a copy): exit 1

```
FAIL "DEV's Expertise" =dev want true got false
FAIL "dev's" =dev want true got false
FAIL "dev's" =s want true got false
FAIL "don't stop" =don want true got false
FAIL "don't stop" =t want true got false
FAIL "l'été" =l want true got false
FAIL "l'été" =ete want true got false
FAIL "O'Reilly" =reilly want true got false
FAIL "O'Reilly" =o want true got false
FAIL "DEV’s Expertise" =dev want true got false
FAIL "O’Reilly" =reilly want true got false
FAILED 11/19
```
