# ORION AI — independent dashboard, v2.3.68
Native menu: RADAR, CUTREMUR, ORION, SLIP, ROI, PROFIL. Based on release 2.3.67, not old main.

Read-only endpoint: GET /api/orion/research on existing authenticated origin. Response: {source:"ORION_AI",simulation_only:true,updated_at,summary,metrics:{roi_display,win,loss,void,pending},pending:[],history:[],sections:[{title,rows:[]}]} where rows contain label,status,date,detail. Additional sections can be chosen by the agent, without a new APK. Use existing authorization, no credentials in payload. Endpoint not deployed by this change; UI reports unavailability. No real-money actions. No changes to existing filters. Notifications informational and opt-in only. Signed release requires original signing identity and verification.
