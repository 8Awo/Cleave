(() => {
    'use strict';

    const SAMPLE_RATE = 60;
    const UNITS_PER_BLOCK = 16;
    const TEXTURE_SIZE = 32;
    const EPSILON = 1e-5;
    const MAX_FLOAT = 3.4028234663852886e38;
    let exportAction;
    let convertArmAction;
    let exporting = false;

    function requireCondition(condition, message) {
        if (!condition)
            throw new Error(message);
    }

    function finite(values, size) {
        return values?.length === size && Array.from(values).every(value => Number.isFinite(value) && Math.abs(value) <= MAX_FLOAT);
    }

    function close(a, b) {
        return Math.abs(a - b) <= EPSILON;
    }

    function allNear(values, expected) {
        return finite(values, expected.length) && expected.every((value, i) => close(values[i], value));
    }

    function findRig() {
        requireCondition(OutlinerElement.types.camera, 'Install and enable the Cameras plugin first.');
        const weapons = Group.all.filter(group => group.name === 'weapon_mesh');
        const cameras = Outliner.elements.filter(element => element.type === 'camera' && element.name === 'fp_camera');
        requireCondition(weapons.length === 1, 'Exactly one group named weapon_mesh is required.');
        requireCondition(cameras.length === 1, 'Exactly one Cameras element named fp_camera is required.');
        const weapon = weapons[0];
        const camera = cameras[0];
        requireCondition(weapon.mesh && camera.mesh, 'The weapon and camera must have preview meshes.');
        requireCondition(Number.isFinite(camera.fov) && camera.fov >= 1 && camera.fov <= 160, 'fp_camera has an invalid default FOV.');
        const bladeNodes = findBladeNodes(weapon);
        const weaponCubes = weapon.children.filter(node => !bladeNodes.includes(node));
        const center = findWeaponCenter(weapon, weaponCubes);
        const blade = bladeNodes.length === 0 ? null : {
            base: socketLocalPosition(bladeNodes[0], weapon, center),
            tip: socketLocalPosition(bladeNodes[1], weapon, center)
        };
        if (blade) {
            const distance = new THREE.Vector3().fromArray(blade.base.map(Math.fround))
                .distanceTo(new THREE.Vector3().fromArray(blade.tip.map(Math.fround)));
            requireCondition(Number.isFinite(Math.fround(distance * distance)) && distance > 0.0001,
                'Blade sockets must have different positions and a valid length greater than 0.0001 blocks.');
        }
        return {weapon, weaponCubes, camera, center, blade, bladeNodes, rightArm: findArm('right_arm'), leftArm: findArm('left_arm')};
    }

    function findBladeNodes(weapon) {
        const names = ['blade_base', 'blade_tip'];
        const elements = [...Group.all, ...Outliner.elements];
        const matches = names.map(name => elements.filter(node => node.name === name));
        if (matches.every(nodes => nodes.length === 0))
            return [];

        return matches.map((nodes, i) => {
            const name = names[i];
            requireCondition(nodes.length === 1, 'Exactly one ' + name + ' is required.');
            const node = nodes[0];
            requireCondition(node.type === 'locator' || node.type === 'null_object', name + ': expected a locator or null object.');
            requireCondition(weapon.children.includes(node), name + ': must be a direct child of weapon_mesh.');
            requireCondition(node.mesh && finite(node.position, 3), name + ': invalid socket.');
            requireCondition(!node.ik_target, name + ': socket must not drive an IK target.');
            return node;
        });
    }

    function socketLocalPosition(node, weapon, center) {
        const position = new THREE.Vector3().fromArray(node.position)
            .sub(new THREE.Vector3().fromArray(weapon.origin)).sub(center).divideScalar(UNITS_PER_BLOCK).toArray();
        requireCondition(finite(position, 3), node.name + ': invalid local position.');
        return position;
    }

    function findArm(name) {
        const groups = Group.all.filter(group => group.name === name);
        requireCondition(groups.length === 1, 'Exactly one group named ' + name + ' is required.');
        const group = groups[0];
        requireCondition(group.mesh && finite(group.origin, 3), name + ': invalid group origin or preview mesh.');
        requireCondition(group.children.length === 1, name + ': expected exactly one direct arm cube.');
        const cube = group.children[0];
        requireCondition(cube.type === 'cube' && cube.mesh && cube.export !== false, name + ': expected an exported direct cube.');
        requireCondition(finite(cube.from, 3) && finite(cube.to, 3), name + ': invalid cube bounds.');
        requireCondition(!cube.inflate && allNear(cube.rotation, [0, 0, 0]) && allNear(cube.stretch, [1, 1, 1]),
            name + ': cube rotation, inflation or stretching is not supported. Animate the group instead.');

        const from = new THREE.Vector3().fromArray(cube.from);
        const to = new THREE.Vector3().fromArray(cube.to);
        requireCondition(allNear(to.clone().sub(from).toArray(), [4, 12, 4]), name + ': expected a 4 x 12 x 4 arm cube.');
        const center = from.add(to).multiplyScalar(0.5).sub(new THREE.Vector3().fromArray(group.origin));
        return {group, cube, center};
    }

    function findWeaponCenter(weapon, cubes) {
        requireCondition(finite(weapon.origin, 3), 'weapon_mesh has an invalid origin.');
        requireCondition(cubes.length > 0, 'weapon_mesh must contain the extruded texture cubes.');
        let center;
        let sourceTexture;

        for (const cube of cubes) {
            const label = 'weapon_mesh / ' + cube.name;
            requireCondition(cube.type === 'cube' && cube.mesh && cube.export !== false, label + ': expected an exported direct cube.');
            requireCondition(finite(cube.from, 3) && finite(cube.to, 3), label + ': invalid cube bounds.');
            requireCondition(!cube.inflate && allNear(cube.rotation, [0, 0, 0]) && allNear(cube.stretch, [1, 1, 1]), label + ': cube rotation, inflation or stretching is not supported.');
            const face = cube.faces?.south;
            requireCondition(face && face.enabled !== false && !face.rotation && finite(face.uv, 4), label + ': expected an unrotated south-face UV.');
            const texture = face.getTexture();
            requireCondition(texture && typeof texture.getUVWidth === 'function' && typeof texture.getUVHeight === 'function', label + ': missing south-face texture.');
            const width = texture.getUVWidth();
            const height = texture.getUVHeight();
            requireCondition(width === TEXTURE_SIZE && height === TEXTURE_SIZE, label + ': the HeavyMetal scale-2 item requires a 32 x 32 UV canvas.');
            requireCondition(!sourceTexture || sourceTexture === texture, label + ': all weapon cubes must use the same texture.');
            sourceTexture = texture;

            const [u0, v0, u1, v1] = face.uv;
            const [x0, y0, z0] = cube.from;
            const [x1, y1, z1] = cube.to;
            requireCondition(u0 >= -EPSILON && v0 >= -EPSILON && u1 <= width + EPSILON && v1 <= height + EPSILON
                && u1 > u0 && v1 > v0 && z1 > z0 && close(x1 - x0, u1 - u0) && close(y1 - y0, v1 - v0),
            label + ': UVs must match the extrusion at one model unit per UV unit.');

            // South-face UVs locate the full texture canvas, even when transparent margins were not extruded.
            const candidate = new THREE.Vector3(x0 - u0 + width / 2, y1 + v0 - height / 2, (z0 + z1) / 2);
            requireCondition(!center || candidate.distanceTo(center) <= EPSILON, label + ': inconsistent texture center. Check Extrude UV alignment.');
            center = candidate;
        }

        return center.sub(new THREE.Vector3().fromArray(weapon.origin));
    }

    function rigidPose(mesh, name) {
        mesh.updateWorldMatrix(true, false);
        const matrix = mesh.matrixWorld;
        requireCondition(finite(matrix.elements, 16), name + ': non-finite transform.');
        const x = new THREE.Vector3().setFromMatrixColumn(matrix, 0);
        const y = new THREE.Vector3().setFromMatrixColumn(matrix, 1);
        const z = new THREE.Vector3().setFromMatrixColumn(matrix, 2);
        requireCondition(close(x.lengthSq(), 1) && close(y.lengthSq(), 1) && close(z.lengthSq(), 1)
            && close(x.dot(y), 0) && close(x.dot(z), 0) && close(y.dot(z), 0) && close(matrix.determinant(), 1),
        name + ': animated scale, reflection or shear cannot be represented by HeavyMetal.');
        return {
            position: new THREE.Vector3().setFromMatrixPosition(matrix),
            rotation: new THREE.Quaternion().setFromRotationMatrix(matrix).normalize()
        };
    }

    function quaternionArray(rotation, previous) {
        rotation.normalize();
        let values = rotation.toArray();
        requireCondition(finite(values, 4), 'Invalid quaternion.');
        if (previous && values.reduce((dot, value, i) => dot + value * previous[i], 0) < 0)
            values = values.map(value => -value);
        return values;
    }

    function relativeGroupPose(group, center, cameraPose, inverseCamera, previousRotation) {
        const pose = rigidPose(group.mesh, group.name);
        const position = center.clone().applyMatrix4(group.mesh.matrixWorld)
            .sub(cameraPose.position).applyQuaternion(inverseCamera).divideScalar(UNITS_PER_BLOCK).toArray();
        const rotation = quaternionArray(inverseCamera.clone().multiply(pose.rotation), previousRotation);
        requireCondition(finite(position, 3), group.name + ': invalid position.');
        return {position, rotation};
    }

    function frameAt(rig, baseCamera, previous) {
        const cameraPose = rigidPose(rig.camera.mesh, 'fp_camera');
        const inverseCamera = cameraPose.rotation.clone().invert();
        const inverseBase = baseCamera.rotation.clone().invert();
        const weapon = relativeGroupPose(rig.weapon, rig.center, cameraPose, inverseCamera, previous?.rotation);
        const rightArm = relativeGroupPose(rig.rightArm.group, rig.rightArm.center, cameraPose, inverseCamera, previous?.rightArm.rotation);
        const leftArm = relativeGroupPose(rig.leftArm.group, rig.leftArm.center, cameraPose, inverseCamera, previous?.leftArm.rotation);
        const cameraPosition = cameraPose.position.clone().sub(baseCamera.position)
            .applyQuaternion(inverseBase).divideScalar(UNITS_PER_BLOCK).toArray();
        const cameraRotation = quaternionArray(inverseBase.clone().multiply(cameraPose.rotation), previous?.cameraRotation);
        const fov = rig.camera.mesh.fov ?? rig.camera.fov;
        requireCondition(Number.isFinite(fov) && fov >= 1 && fov <= 160, 'fp_camera has an invalid animated FOV.');
        requireCondition(finite(cameraPosition, 3), 'fp_camera: invalid position.');

        return {...weapon, cameraPosition, cameraRotation, cameraFovOffset: fov - baseCamera.fov, rightArm, leftArm};
    }

    function validateClips(animations) {
        requireCondition(animations.length > 0, 'There are no animations to export.');
        const names = new Set();
        return animations.map(animation => {
            const name = animation.name;
            requireCondition(typeof name === 'string' && /^[a-z0-9_.-]+$/.test(name) && !name.endsWith('.')
                && !/^(con|prn|aux|nul|com[1-9]|lpt[1-9])(?:\.|$)/i.test(name),
            'Use a valid Minecraft resource filename for every animation (lowercase a-z, 0-9, _, -, .).');
            requireCondition(!names.has(name), 'Duplicate animation filename: ' + name + '.json');
            names.add(name);
            const duration = animation.getMaxLength();
            requireCondition(Number.isFinite(duration) && duration >= 0 && duration <= 1000, name + ': animation duration must be between 0 and 1000 seconds.');
            return {animation, name, duration, events: exportEvents(animation, duration)};
        });
    }

    function exportEvents(animation, duration) {
        const commands = [];
        const label = animation.name + ': ';
        const notifyTypes = new Set(['sound', 'hit', 'equip_sound']);
        const statePattern = /^(trail)_(start|end)$/;
        const legacyHitPattern = /^hit_(start|end)$/;
        for (const marker of animation.markers ?? []) {
            if (typeof marker?.name !== 'string')
                continue;
            const name = marker.name.trim();
            const prefixed = name.startsWith('hm:');
            const tokens = (prefixed ? name.slice(3) : name).split('+').map(value => value.trim());
            if (!prefixed && !tokens.some(command => notifyTypes.has(command) || statePattern.test(command) || legacyHitPattern.test(command)))
                continue;

            const time = marker.time;
            requireCondition(Number.isFinite(time) && time >= 0 && time <= duration, label + 'Invalid event time.');

            for (const command of tokens) {
                if (notifyTypes.has(command)) {
                    commands.push({type: command, action: 'notify', time});
                    continue;
                }
                requireCondition(!legacyHitPattern.test(command), label + command + ' is no longer supported. Use hit instead.');
                const match = statePattern.exec(command);
                requireCondition(match, label + 'Unknown event: ' + command);
                const [, type, action] = match;
                commands.push({type, action, time});
            }
        }

        // Close existing windows before opening new ones at the same time.
        commands.sort((a, b) => a.time - b.time || Number(b.action === 'end') - Number(a.action === 'end'));

        const notifies = [];
        const states = [];
        const openedStates = new Map();
        for (const {type, action, time} of commands) {
            if (action === 'notify') {
                notifies.push({type, time});
            } else if (action === 'start') {
                requireCondition(!openedStates.has(type), label + 'Duplicate state start: ' + type);
                openedStates.set(type, time);
            } else {
                requireCondition(openedStates.has(type), label + 'Missing state start: ' + type);
                const start = openedStates.get(type);
                requireCondition(Math.fround(time) > Math.fround(start), label + 'Invalid state duration: ' + type);
                states.push({type, start, end: time});
                openedStates.delete(type);
            }
        }
        requireCondition(openedStates.size === 0, label + 'Unclosed notify states: ' + [...openedStates.keys()].join(', '));
        states.sort((a, b) => a.start - b.start);
        return {notifies, states};
    }

    function withPreviewState(animations, callback) {
        const nodes = [...Group.all, ...Outliner.elements].filter(node => node.mesh);
        const cameras = nodes.filter(node => node.type === 'camera');
        const transforms = nodes.map(node => {
            const mesh = node.mesh;
            return {mesh, position: mesh.position.clone(), rotation: mesh.rotation.clone(), scale: mesh.scale.clone(),
                preRotation: mesh.pre_rotation, preRotationValue: mesh.pre_rotation?.clone(),
                hasFov: Object.prototype.hasOwnProperty.call(mesh, 'fov'), fov: mesh.fov};
        });
        const links = cameras.map(camera => [camera, camera.linked_preview]);
        const originalAnimators = animations.map(animation => ({
            animation, entries: Object.entries(animation.animators), uuids: Object.values(animation.animators).map(animator => [animator, animator.uuid])
        }));
        const originalTimelineAnimators = Timeline.animators.slice();
        const originalSelectedAnimator = Timeline.selected_animator;
        const originalTime = Timeline.time;
        const originalSelection = Animation.selected;
        const originalContext = Animator.MolangParser.context;
        const originalLastValues = Animator._last_values;
        try {
            // Baking is synchronous. Keep the UI selection, lock flags and playhead untouched.
            for (const [camera] of links)
                camera.linked_preview = '';
            Animator.MolangParser.context = {...originalContext};
            Animator._last_values = {};
            return callback(cameras);
        } finally {
            Timeline.time = originalTime;
            Animation.selected = originalSelection;
            Animator.MolangParser.context = originalContext;
            Animator._last_values = originalLastValues;
            for (const {animation, entries, uuids} of originalAnimators) {
                const originalKeys = new Set(entries.map(([id]) => id));
                for (const id of Object.keys(animation.animators)) {
                    if (!originalKeys.has(id))
                        delete animation.animators[id];
                }
                for (const [id, animator] of entries)
                    animation.animators[id] = animator;
                for (const [animator, uuid] of uuids)
                    animator.uuid = uuid;
            }
            Timeline.animators.splice(0, Timeline.animators.length, ...originalTimelineAnimators);
            Timeline.selected_animator = originalSelectedAnimator;
            for (const {mesh, position, rotation, scale, preRotation, preRotationValue, hasFov, fov} of transforms) {
                mesh.position.copy(position);
                mesh.rotation.copy(rotation);
                mesh.scale.copy(scale);
                if (preRotation) {
                    mesh.pre_rotation = preRotation;
                    preRotation.copy(preRotationValue);
                } else {
                    delete mesh.pre_rotation;
                }
                if (hasFov)
                    mesh.fov = fov;
                else
                    delete mesh.fov;
            }
            for (const [camera, link] of links)
                camera.linked_preview = link;
            Canvas.scene.updateMatrixWorld(true);
            for (const camera of cameras)
                camera.preview_controller.updateGeometry(camera);
            if (Timeline.playing)
                Timeline.last_frame_timecode = performance.now();
        }

    }

    function sampleAnimation(animation, time, cameras) {
        Animation.selected = animation;
        Timeline.time = time;
        Animator.MolangParser.context.animation = animation;
        Animator.showDefaultPose(true);
        for (const camera of cameras)
            camera.mesh.fov = camera.fov;
        Animator.stackAnimations([animation], false, {}, {effects: false});
    }

    function bakeClips(rig, clips) {
        for (const {animation, name} of clips) {
            for (const node of rig.bladeNodes)
                requireCondition(!animation.animators[node.uuid]?.keyframes?.length, name + ': ' + node.name + ': independent socket animation is not supported.');
        }
        return withPreviewState(clips.map(clip => clip.animation), cameras => {
            const result = [];
            Animator.showDefaultPose(true);
            Canvas.scene.updateMatrixWorld(true);
            const baseCamera = {...rigidPose(rig.camera.mesh, 'fp_camera default pose'), fov: rig.camera.fov};
            const cubeMatrices = [
                ...rig.weaponCubes.map(cube => [rig.weapon.name, cube]),
                [rig.rightArm.group.name, rig.rightArm.cube],
                [rig.leftArm.group.name, rig.leftArm.cube]
            ].map(([name, cube]) => [name, cube.mesh, cube.mesh.matrix.clone()]);
            const socketPositions = rig.bladeNodes.map(node => {
                const position = new THREE.Vector3().fromArray(node.position).sub(new THREE.Vector3().fromArray(rig.weapon.origin));
                requireCondition(node.mesh.parent === rig.weapon.mesh && node.mesh.position.distanceTo(position) <= EPSILON,
                    node.name + ': invalid default socket transform.');
                return {node, position};
            });
            for (const {animation, name, duration, events} of clips) {
                const count = Math.ceil(duration * SAMPLE_RATE);
                const frames = [];
                for (let i = 0; i <= count; i++) {
                    // Compute progress first so the last sample is exactly duration, never past it.
                    const time = count === 0 ? 0 : duration * (i / count);
                    try {
                        sampleAnimation(animation, time, cameras);
                        for (const [name, mesh, matrix] of cubeMatrices)
                            requireCondition(allNear(mesh.matrix.elements, matrix.elements), name + ': Independent cube animation is not supported. Animate the group instead.');
                        for (const {node, position} of socketPositions)
                            requireCondition(node.mesh.parent === rig.weapon.mesh && node.mesh.position.distanceTo(position) <= EPSILON,
                                node.name + ': independent socket animation is not supported.');
                        frames.push(frameAt(rig, baseCamera, frames[frames.length - 1]));
                    } catch (error) {
                        throw new Error(name + ' @ ' + time.toFixed(4) + 's: ' + error.message);
                    }
                }
                result.push({name, content: JSON.stringify({duration, frames, ...events, blade: rig.blade})});
            }
            return result;
        });
    }

    function rotationKeyTimes(animation, group, duration) {
        const times = new Set([0, duration]);
        for (let node = group; node && node !== 'root'; node = node.parent) {
            const track = animation.getBoneAnimator(node);
            for (const key of track?.rotation ?? []) {
                requireCondition(Number.isFinite(key.time) && key.time >= 0 && key.time <= duration,
                    animation.name + ' / ' + node.name + ': rotation keyframe is outside the animation length.');
                times.add(key.time);
            }
        }
        return times;
    }

    function continuousEuler(rotation, order, previous) {
        const canonical = new THREE.Euler().setFromQuaternion(rotation, order).toArray().slice(0, 3);
        const alternative = canonical.slice();
        const axes = [...order].map(axis => 'XYZ'.indexOf(axis));
        alternative[axes[0]] += Math.PI;
        alternative[axes[1]] = Math.PI - alternative[axes[1]];
        alternative[axes[2]] += Math.PI;
        const closest = angles => angles.map((angle, i) => angle + 2 * Math.PI * Math.round((previous[i] - angle) / (2 * Math.PI)));
        const distance = angles => angles.reduce((sum, angle, i) => sum + (angle - previous[i]) ** 2, 0);
        const a = closest(canonical);
        const b = closest(alternative);
        return distance(a) <= distance(b) ? a : b;
    }

    function planArmRotations(animations, groups, frameTime, includeGlobal) {
        return withPreviewState(animations, cameras => {
            const plans = [];
            for (const animation of animations) {
                const arms = [];
                const duration = animation.getMaxLength();
                requireCondition(Number.isFinite(duration) && duration >= 0 && duration <= 1000, animation.name + ': invalid animation duration.');
                if (frameTime !== null)
                    requireCondition(Number.isFinite(frameTime) && frameTime >= 0 && frameTime <= duration
                        && (!animation.length || frameTime <= animation.length), animation.name + ': current frame is outside the animation length.');
                for (const group of groups) {
                    const track = animation.getBoneAnimator(group);
                    requireCondition(track && Array.isArray(track.rotation) && group.mesh.fix_rotation, group.name + ': rotation animator is not available.');
                    if (track.rotation_global && !includeGlobal)
                        continue;
                    requireCondition(!track.muted?.rotation, group.name + ': unmute the rotation track before conversion.');
                    requireCondition(!animation.blend_weight || Number(animation.blend_weight) === 1, animation.name + ': conversion requires a blend weight of 1.');
                    requireCondition(frameTime !== null || !animation.length || duration <= animation.length,
                        animation.name + ': rotation conversion requires all keyframes inside the animation length.');
                    requireCondition(new Set(track.rotation.map(key => key.time)).size === track.rotation.length
                        && track.rotation.every(key => key.data_points.length === 1),
                    animation.name + ' / ' + group.name + ': duplicate or multi-point rotation keys cannot be converted safely.');
                    const fix = group.mesh.fix_rotation.clone();
                    const quaternionInterpolation = Format.per_animator_rotation_interpolation ? track.quaternion_interpolation : Format.quaternion_interpolation;
                    const order = quaternionInterpolation ? Format.euler_order : fix.order;
                    const rest = quaternionInterpolation ? [0, 0, 0] : [fix.x, fix.y, fix.z];
                    const inverseFix = quaternionInterpolation ? new THREE.Quaternion().setFromEuler(fix).invert() : null;
                    const times = frameTime === null ? rotationKeyTimes(animation, group, duration) : new Set([frameTime]);
                    arms.push({group, track, wasGlobal: track.rotation_global, times, order, rest, inverseFix,
                        previous: rest, samples: new Map()});
                }
                if (!arms.length)
                    continue;
                const times = [...new Set(arms.flatMap(arm => [...arm.times]))].sort((a, b) => a - b);
                try {
                    // Treat the original values as local rotations even when Global Space is enabled.
                    for (const arm of arms)
                        arm.track.rotation_global = false;
                    for (const time of times) {
                        sampleAnimation(animation, time, cameras);
                        for (const arm of arms) {
                            if (!arm.times.has(time))
                                continue;
                            const world = rigidPose(arm.group.mesh, arm.group.name).rotation;
                            // Quaternion interpolation composes the rest quaternion; Euler interpolation adds rest angles.
                            const target = arm.inverseFix ? arm.inverseFix.clone().multiply(world) : world;
                            const angles = continuousEuler(target, arm.order, arm.previous);
                            arm.previous = angles;
                            const values = angles.map((angle, i) => (angle - arm.rest[i]) * 180 / Math.PI);
                            requireCondition(finite(values, 3), arm.group.name + ': invalid converted rotation.');
                            arm.samples.set(time, {world, values});
                        }
                    }
                } finally {
                    for (const arm of arms)
                        arm.track.rotation_global = arm.wasGlobal;
                }
                plans.push({animation, arms, times});
            }
            return plans;
        });
    }

    function verifyArmRotations(plans) {
        withPreviewState(plans.map(plan => plan.animation), cameras => {
            for (const {animation, arms, times} of plans) {
                for (const time of times) {
                    sampleAnimation(animation, time, cameras);
                    for (const arm of arms) {
                        const sample = arm.samples.get(time);
                        if (!sample)
                            continue;
                        const world = rigidPose(arm.group.mesh, arm.group.name).rotation;
                        requireCondition(Math.abs(world.dot(sample.world)) >= 1 - 1e-7,
                            animation.name + ' / ' + arm.group.name + ' @ ' + time.toFixed(4) + 's: converted rotation does not preserve the original pose.');
                    }
                }
            }
        });
    }

    function convertArmRotations(animations, frameTime = null, includeGlobal = false) {
        requireCondition(animations.length > 0, 'Select an animation to convert.');
        const groups = ['right_arm', 'left_arm'].map(name => {
            const matches = Group.all.filter(group => group.name === name);
            requireCondition(matches.length === 1 && matches[0].mesh, 'Exactly one group named ' + name + ' is required.');
            return matches[0];
        });
        const plans = planArmRotations(animations, groups, frameTime, includeGlobal);
        requireCondition(plans.length > 0, 'Both arms already rotate in global space. Enable "Include already-global arms" if their keyframe values are still local rotations.');

        Undo.initEdit({animations: plans.map(plan => plan.animation), selection: true});
        try {
            for (const {animation, arms} of plans) {
                for (const arm of arms) {
                    const track = animation.getBoneAnimator(arm.group);
                    const existing = new Map(track.rotation.map(key => [key.time, key]));
                    track.rotation_global = true;
                    for (const [time, {values}] of arm.samples) {
                        const [x, y, z] = values.map(String);
                        let key = existing.get(time);
                        if (frameTime !== null && !key) {
                            key = track.rotation.filter(frame => Math.abs(frame.time - time) < 1 / 1200)
                                .sort((a, b) => Math.abs(a.time - time) - Math.abs(b.time - time))[0];
                        }
                        const data = {channel: 'rotation', time: key?.time ?? time,
                            interpolation: frameTime !== null && key ? key.interpolation : 'linear', data_points: [{x, y, z}]};
                        if (key)
                            key.extend(data);
                        else
                            requireCondition(track.addKeyframe(data), arm.group.name + ': could not create a rotation keyframe.');
                    }
                }
            }
            verifyArmRotations(plans);
            Undo.finishEdit(frameTime === null ? 'Convert arm rotations to global space' : 'Convert arm rotations at current frame');
        } catch (error) {
            Undo.cancelEdit(true);
            Animator.preview();
            throw error;
        }
        TickUpdates.keyframe_selection = true;
        Animator.preview();
        Blockbench.showQuickMessage(frameTime === null ? 'Converted arm rotations in ' + plans.length + ' animation(s).' : 'Converted arm rotations at the current frame.');
    }

    function openArmConverter() {
        if (exporting)
            return;
        new Dialog('heavy_metal_convert_arm_rotation_dialog', {
            title: 'Convert Local Arm Rotations to Global',
            form: {
                scope: {label: 'Scope', type: 'select', options: {frame: 'Current frame only (other keys not converted)', selected: 'Selected animation', all: 'All animations'}, value: 'selected'},
                includeGlobal: {label: 'Include already-global arms (treat values as local)', type: 'checkbox', value: false}
            },
            onConfirm(form) {
                try {
                    const animations = form.scope === 'all' ? Animation.all.slice() : [Animation.selected].filter(Boolean);
                    convertArmRotations(animations, form.scope === 'frame' ? Timeline.time : null, form.includeGlobal === true);
                } catch (error) {
                    showError(error, 'Arm Rotation Conversion Failed');
                }
            }
        }).show();
    }

    async function exportAnimations(choice) {
        if (exporting)
            return;
        exporting = true;
        try {
            requireCondition(Project && Modes.animate, 'Open the viewmodel project in Animate mode.');
            const all = choice === 'all';
            const animations = all ? Animation.all.slice() : Animation.all.filter(animation => animation.uuid === choice);
            const files = bakeClips(findRig(), validateClips(animations));
            if (all) {
                const zip = new JSZip();
                for (const {name, content} of files)
                    zip.file(name + '.json', content);
                const content = await zip.generateAsync({type: 'blob', compression: 'DEFLATE'});
                Blockbench.export({type: 'HeavyMetal Animations', extensions: ['zip'], name: 'heavy_metal_animations', content, savetype: 'zip'});
            } else {
                const file = files[0];
                Blockbench.export({type: 'HeavyMetal Animation', extensions: ['json'], name: file.name, content: file.content});
            }
        } finally {
            exporting = false;
        }
    }

    function showError(error, title = 'HeavyMetal Export Failed') {
        console.error('[HeavyMetal Exporter]', error);
        Blockbench.showMessageBox({title, icon: 'error', message: error.message});
    }

    function openExporter() {
        if (exporting)
            return;
        const animations = Animation.all.slice();
        if (animations.length === 0) {
            showError(new Error('There are no animations to export.'));
            return;
        }
        const options = Object.fromEntries(animations.map(animation => [animation.uuid, animation.name]));
        options.all = 'All animations (ZIP)';
        new Dialog('heavy_metal_export_dialog', {
            title: 'Export HeavyMetal Animations',
            form: {
                animation: {label: 'Animation', type: 'select', options, value: Animation.selected?.uuid || animations[0].uuid}
            },
            onConfirm(form) {
                exportAnimations(form.animation).catch(showError);
            }
        }).show();
    }

    BBPlugin.register('heavy_metal_exporter', {
        title: 'HeavyMetal Animation Exporter',
        author: 'HeavyMetal',
        icon: 'movie',
        description: 'Bake weapon, arms, camera, timed events and blade sockets into HeavyMetal viewmodel clips at 60 Hz.',
        version: '1.6.2',
        min_version: '5.2.3',
        variant: 'desktop',
        tags: ['Minecraft: Java Edition', 'Animation'],
        onload() {
            exportAction = new Action('export_heavy_metal_animation', {
                name: 'Export HeavyMetal Animations...',
                icon: 'movie',
                category: 'file',
                condition: () => !!Project && Modes.animate,
                click: openExporter
            });
            MenuBar.addAction(exportAction, 'file.export.0');
            convertArmAction = new Action('heavy_metal_convert_arm_rotations', {
                name: 'Convert Local Arm Rotations to Global...',
                icon: 'sync',
                category: 'animation',
                condition: () => !!Project && Modes.animate && !!Animation.selected,
                click: openArmConverter
            });
            MenuBar.addAction(convertArmAction, 'animation.0');
        },
        onunload() {
            exportAction?.delete();
            convertArmAction?.delete();
        }
    });
})();
