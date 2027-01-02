cd /tmp/claude-0/s/643875464020/scratchpad/ep4; rm -f hi.done
one(){ mkdir -p f/h_$1; ffmpeg -v error -y -threads 1 -i $2 -vf "minterpolate=fps=72:mi_mode=mci:mc_mode=aobmc:me_mode=bidir:vsbmc=1:scd=none,scale=1080:1920:force_original_aspect_ratio=increase:flags=lanczos,crop=1080:1920,unsharp=5:5:0.5" -q:v 3 f/h_$1/%04d.jpg; }; export -f one
K=../kv; D=../drama
printf '%s\n' "phone $K/u_phone.mp4" "eve $K/u_eve.mp4" "office $K/office_u.mp4" "shirt $K/u_shirt.mp4" "board $K/u_board.mp4" "arm $K/u_arm.mp4" "happy $K/u_happy.mp4" "side $K/u_side.mp4" "front $K/u_front.mp4" "heel $K/u_heel.mp4" "n4 $D/n4.mp4" "n5 $D/n5.mp4" "lip1 $D/lip1.mp4" "duo ../ep3/v_duo.mp4" | xargs -P 4 -L 1 bash -c 'one $0 $1'; echo ok > hi.done
