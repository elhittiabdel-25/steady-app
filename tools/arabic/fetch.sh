#!/bin/bash
# fetch.sh <folder> <parts>: brings the recorded lines of a finished run of "Arabic voices" here (branches ar-voices-0 …), into <folder>/<part>
D=$1; N=$2; mkdir -p $D; cd /home/claude/steady-app
for n in $(seq 0 $((N-1))); do git fetch -q --depth 1 origin "+refs/heads/ar-voices-$n:refs/remotes/origin/ar-voices-$n" 2>/dev/null || { echo "no part $n"; continue; }; rm -rf $D/$n; mkdir -p $D/$n; git archive origin/ar-voices-$n | tar xf - -C $D/$n; done
cat $D/*/info_*.json | python3 -c "
import sys,json; d=json.JSONDecoder(); s=sys.stdin.read(); i=0; n=0
while i<len(s): o,j=d.raw_decode(s,i); n+=len(o); i=j
print(n,'lines here')"
