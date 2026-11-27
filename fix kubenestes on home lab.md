I have a small home lab setup where I run Kubernetes for testing and development purposes. However, I've been facing some issues with my Kubernetes cluster, and I need to fix it. Here are the steps I plan to take to troubleshoot and resolve the problems:
I have a home router and and extenter , the externer has been changin g the IP address of my Kubernetes nodes, which is causing connectivity issues. To fix this, I will assign static IP addresses to my Kubernetes nodes to ensure they remain consistent.
the below table shows the old and new ip addresses for my Kubernetes nodes:
VM	Old IP	New IP
control-panel-001	192.168.1.21	192.168.1.20
control-panel-002	192.168.1.22	192.168.1.21
control-panel-003	192.168.1.52	192.168.1.51
kube-node-001	192.168.1.105	192.168.1.104
kube-node-002	192.168.1.199	192.168.1.198
kube-node-003	192.168.1.143	192.168.1.142

I have a installer server on 192.168.1.44 which has the kubespary ansible playbooks and configuration files. 
located at /home/vishwas/kubespray/kubespray

this server can be access via vishwas@192.168.1.44, can we investigate and fix the issue and bring the kubernetes cluster back to a healthy state. 