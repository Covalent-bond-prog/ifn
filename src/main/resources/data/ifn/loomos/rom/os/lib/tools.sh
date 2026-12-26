cd /os/src/loomutils || exit 2
if test -z "$1"; then
    ls | wc -l
else
    ls | grep -F -- "$1"
fi
