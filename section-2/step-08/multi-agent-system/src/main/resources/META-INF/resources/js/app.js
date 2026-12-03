
let currentSortColumn = 'id';
let currentSortDirection = 'asc';
let carsData = [];
let currentFilterText = '';
let currentFilterField = 'all';
let lastUpdatedCarId = null;
let processingCarIds = new Map();

document.addEventListener('DOMContentLoaded', function() {
    loadAllCars();
    
    setupEventListeners();
    
    setupSorting();
    
    startApprovalPolling();
});

function loadAllCars() {
    fetch('/cars')
        .then(response => {
            if (!response.ok) {
                throw new Error('Network response was not ok');
            }
            return response.json();
        })
        .then(cars => {
            carsData = cars;

            processingCarIds.forEach((submittedAt, carId) => {
                const car = cars.find(c => c.id === carId);
                if ((!car || car.status !== 'PROCESSING') && Date.now() - submittedAt > 5000) {
                    processingCarIds.delete(carId);
                }
            });

            sortCars();
            
            populateFleetStatusTable(carsData);
        })
        .catch(error => {
            console.error('Error fetching cars:', error);
            displayError('Failed to load car data. Please try again later.');
        });
}

function setupSorting() {
    const sortableHeaders = document.querySelectorAll('.sortable');
    
    sortableHeaders.forEach(header => {
        header.addEventListener('click', function() {
            const column = this.getAttribute('data-sort');
            
            if (column === currentSortColumn) {
                currentSortDirection = currentSortDirection === 'asc' ? 'desc' : 'asc';
            } else {
                currentSortColumn = column;
                currentSortDirection = 'asc';
            }
            
            updateSortHeaders();
            
            sortCars();
            populateFleetStatusTable(carsData);
        });
    });
}

function updateSortHeaders() {
    document.querySelectorAll('.sortable').forEach(header => {
        header.classList.remove('sort-asc', 'sort-desc');
    });
    
    const currentHeader = document.querySelector(`.sortable[data-sort="${currentSortColumn}"]`);
    if (currentHeader) {
        currentHeader.classList.add(currentSortDirection === 'asc' ? 'sort-asc' : 'sort-desc');
    }
}

function sortCars() {
    carsData.sort((a, b) => {
        let valueA, valueB;
        
        if (currentSortColumn === 'status') {
            valueA = getStatusDisplay(a.status);
            valueB = getStatusDisplay(b.status);
        } else {
            valueA = a[currentSortColumn];
            valueB = b[currentSortColumn];
        }
        
        if (currentSortColumn === 'id' || currentSortColumn === 'year') {
            valueA = Number(valueA) || 0;
            valueB = Number(valueB) || 0;
        }
        
        if (valueA < valueB) {
            return currentSortDirection === 'asc' ? -1 : 1;
        }
        if (valueA > valueB) {
            return currentSortDirection === 'asc' ? 1 : -1;
        }
        return 0;
    });
}

function filterCars() {
    if (!currentFilterText) {
        return carsData;
    }
    
    return carsData.filter(car => {
        const filterText = currentFilterText.toLowerCase();
        
        if (currentFilterField !== 'all') {
            let fieldValue = car[currentFilterField];
            
            if (currentFilterField === 'status') {
                fieldValue = getStatusDisplay(fieldValue);
            }
            
            return String(fieldValue).toLowerCase().includes(filterText);
        }
        
        return (
            String(car.id).toLowerCase().includes(filterText) ||
            car.make.toLowerCase().includes(filterText) ||
            car.model.toLowerCase().includes(filterText) ||
            String(car.year).toLowerCase().includes(filterText) ||
            (car.condition && car.condition.toLowerCase().includes(filterText)) ||
            getStatusDisplay(car.status).toLowerCase().includes(filterText)
        );
    });
}

function populateFleetStatusTable(cars) {
    const tableBody = document.getElementById('fleet-status-table-body');
    tableBody.innerHTML = '';
    
    const filteredCars = currentFilterText ? filterCars() : cars;
    
    if (filteredCars.length === 0) {
        tableBody.innerHTML = '<tr><td colspan="7">No cars match your filter criteria</td></tr>';
        return;
    }
    
    filteredCars.forEach(car => {
        const row = document.createElement('tr');
        
        if (car.id === lastUpdatedCarId) {
            row.classList.add('highlight-row');
            setTimeout(() => {
                lastUpdatedCarId = null;
            }, 3000);
        }
        
        const statusPillClass = getStatusPillClass(car.status);
        
        let actionCell = '';
        if (car.status === 'RENTED' || car.status === 'AT_CLEANING' || car.status === 'IN_MAINTENANCE') {
            const isProcessing = processingCarIds.has(car.id);
            actionCell = `
                <td>
                    <form onsubmit="processFeedback(event, ${car.id}, '${car.status}')">
                        <input type="file" id="car-image-${car.id}" accept="image/*" ${isProcessing ? 'disabled' : ''}>
                        <input type="text" class="feedback-input" id="feedback-${car.id}" placeholder="Enter feedback" ${isProcessing ? 'disabled' : ''}>
                        <button type="submit" class="return-button" ${isProcessing ? 'disabled' : ''}>${isProcessing ? 'Processing...' : 'Return'}</button>
                    </form>
                </td>`;
        } else {
            actionCell = `<td></td>`;
        }

        row.innerHTML = `
            <td>${car.id}</td>
            <td>${car.make}</td>
            <td>${car.model}</td>
            <td>${car.year}</td>
            <td>${car.condition || 'N/A'}</td>
            <td><span class="status-pill ${statusPillClass}">${getStatusDisplay(car.status)}</span></td>
            ${actionCell}
        `;

        tableBody.appendChild(row);
    });
}

function processFeedback(event, carId, status) {
    event.preventDefault();

    if (processingCarIds.has(carId)) return;

    const feedback = document.getElementById(`feedback-${carId}`).value;
    const button = event.target.querySelector('button');

    processingCarIds.set(carId, Date.now());
    button.disabled = true;
    button.classList.add('loading');
    button.textContent = 'Processing...';

    const statusLabels = {
        'RENTED': 'rental',
        'AT_CLEANING': 'cleaning',
        'IN_MAINTENANCE': 'maintenance'
    };

    const imageInput = document.getElementById(`car-image-${carId}`);
    const formData = new FormData();
    formData.append('feedback', feedback);
    if (imageInput && imageInput.files.length > 0) {
        formData.append('carImage', imageInput.files[0]);
    }

    fetch(`/car-management/return/${carId}`, {
        method: 'POST',
        body: formData
    })
    .then(response => {
        if (!response.ok) throw new Error('Network response was not ok');
        showNotification(`Car ${carId} return submitted — processing in background…`);
    })
    .catch(error => {
        console.error(`Error returning car from ${statusLabels[status]}:`, error);
        displayError(`Failed to process ${statusLabels[status]} return. Please try again.`);
        processingCarIds.delete(carId);
        loadAllCars();
    });
}

function getStatusClass(status) {
    switch(status) {
        case 'RENTED':
            return 'status-rented';
        case 'AT_CLEANING':
            return 'status-cleaning';
        case 'IN_MAINTENANCE':
            return 'status-maintenance';
        case 'AVAILABLE':
            return 'status-available';
        case 'PENDING_DISPOSITION':
            return 'status-disposition';
        case 'PROCESSING':
            return 'status-maintenance';
        default:
            return '';
    }
}

function getStatusPillClass(status) {
    switch(status) {
        case 'RENTED':
            return 'status-pill-rented';
        case 'AT_CLEANING':
            return 'status-pill-cleaning';
        case 'IN_MAINTENANCE':
            return 'status-pill-maintenance';
        case 'AVAILABLE':
            return 'status-pill-available';
        case 'PENDING_DISPOSITION':
            return 'status-pill-disposition';
        case 'PROCESSING':
            return 'status-pill-processing';
        default:
            return '';
    }
}

function getStatusDisplay(status) {
    switch(status) {
        case 'RENTED':
            return 'Rented';
        case 'AT_CLEANING':
            return 'At Cleaning';
        case 'IN_MAINTENANCE':
            return 'In Maintenance';
        case 'AVAILABLE':
            return 'Available to Rent';
        case 'PENDING_DISPOSITION':
            return 'Pending Disposition';
        case 'PROCESSING':
            return 'Processing…';
        default:
            return status;
    }
}

function setupEventListeners() {
    const refreshButton = document.getElementById('refresh-button');
    if (refreshButton) {
        refreshButton.addEventListener('click', loadAllCars);
    }
    
    const filterInput = document.getElementById('fleet-filter');
    if (filterInput) {
        filterInput.addEventListener('input', function() {
            currentFilterText = this.value;
            populateFleetStatusTable(carsData);
        });
    }
    
    const filterField = document.getElementById('filter-field');
    if (filterField) {
        filterField.addEventListener('change', function() {
            currentFilterField = this.value;
            populateFleetStatusTable(carsData);
        });
    }
    
    const clearFilterButton = document.getElementById('clear-filter');
    if (clearFilterButton) {
        clearFilterButton.addEventListener('click', function() {
            const filterInput = document.getElementById('fleet-filter');
            const filterField = document.getElementById('filter-field');
            
            currentFilterText = '';
            currentFilterField = 'all';
            
            if (filterInput) filterInput.value = '';
            if (filterField) filterField.value = 'all';
            
            populateFleetStatusTable(carsData);
        });
    }
}

function displayError(message) {
    const errorDiv = document.getElementById('error-message');
    if (errorDiv) {
        errorDiv.textContent = message;
        errorDiv.style.display = 'block';
        
        setTimeout(() => {
            errorDiv.style.display = 'none';
        }, 5000);
    } else {
        alert(message);
    }
}

function showNotification(message) {
    const notificationDiv = document.getElementById('notification');
    if (notificationDiv) {
        notificationDiv.textContent = message;
        notificationDiv.style.display = 'block';
        
        setTimeout(() => {
            notificationDiv.style.display = 'none';
        }, 3000);
    }
}



let approvalPollingInterval = null;
let lastApprovalCount = 0;
let isModalOpen = false;


async function loadPendingApprovals() {
    try {
        const response = await fetch('/api/approvals/pending');
        const proposals = await response.json();
        
        const floatBtn = document.getElementById('approval-notification-btn');
        const countBadge = floatBtn.querySelector('.approval-count-badge');
        
        if (proposals.length > lastApprovalCount && lastApprovalCount >= 0) {
            if (proposals.length > 0) {
                showBrowserNotification('🚨 Approval Required',
                    `${proposals.length} vehicle disposition${proposals.length > 1 ? 's' : ''} awaiting your approval`);
            }
        }
        lastApprovalCount = proposals.length;
        
        if (proposals.length > 0) {
            floatBtn.style.display = 'flex';
            countBadge.textContent = proposals.length;
        } else {
            floatBtn.style.display = 'none';
            if (isModalOpen) {
                closeApprovalModal();
            }
        }
        
        if (isModalOpen) {
            const modalBody = document.getElementById('approval-modal-body');
            if (!proposals || proposals.length === 0) {
                modalBody.innerHTML = '<p style="text-align: center; padding: 40px; color: #666;">No pending approvals at this time.</p>';
            } else {
                const renderedIds = new Set(
                    [...modalBody.querySelectorAll('.approval-card')].map(el => el.id)
                );
                proposals.forEach(proposal => {
                    if (!renderedIds.has(`approval-${proposal.id}`)) {
                        const card = createApprovalCard(proposal);
                        modalBody.appendChild(card);
                    }
                });
            }
        }
    } catch (error) {
        console.error('Error loading pending approvals:', error);
    }
}

function openApprovalModal() {
    isModalOpen = true;
    const modal = document.getElementById('approval-modal');
    modal.style.display = 'flex';
    
    loadModalContent();
}

function closeApprovalModal() {
    isModalOpen = false;
    document.getElementById('approval-modal').style.display = 'none';
}

async function loadModalContent() {
    try {
        const response = await fetch('/api/approvals/pending');
        const proposals = await response.json();
        const modalBody = document.getElementById('approval-modal-body');
        
        if (!proposals || proposals.length === 0) {
            modalBody.innerHTML = '<p style="text-align: center; padding: 40px; color: #666;">No pending approvals at this time.</p>';
        } else {
            modalBody.innerHTML = '';
            proposals.forEach(proposal => {
                const card = createApprovalCard(proposal);
                modalBody.appendChild(card);
            });
        }
    } catch (error) {
        console.error('Error loading modal content:', error);
    }
}

function showBrowserNotification(title, body) {
    if (!("Notification" in window)) {
        return;
    }
    
    if (Notification.permission === "granted") {
        new Notification(title, { body, icon: '/favicon.ico' });
    } else if (Notification.permission !== "denied") {
        Notification.requestPermission().then(permission => {
            if (permission === "granted") {
                new Notification(title, { body, icon: '/favicon.ico' });
            }
        });
    }
}

function createApprovalCard(proposal) {
    const card = document.createElement('div');
    card.className = 'approval-card';
    card.id = `approval-${proposal.id}`;
    
    card.innerHTML = `
        <div class="approval-card-header">
            <div class="vehicle-title">
                <span class="vehicle-icon">🚗</span>
                <h3>${proposal.carYear} ${proposal.carMake} ${proposal.carModel}</h3>
            </div>
            <div class="vehicle-value">${proposal.carValue}</div>
        </div>
        
        <div class="approval-card-body">
            <div class="info-row">
                <span class="info-label">Car #${proposal.carNumber}</span>
                <span class="info-label">Condition: ${proposal.carCondition}</span>
            </div>
            
            <div class="damage-section">
                <div class="section-title">Damage Report</div>
                <div class="damage-text">${proposal.rentalFeedback || 'No feedback provided'}</div>
            </div>
            
            <div class="proposal-section">
                <div class="section-title">AI Recommendation</div>
                <div class="proposal-action">
                    <span class="action-badge">${proposal.proposedDisposition}</span>
                    <span class="action-reason">${proposal.dispositionReason}</span>
                </div>
            </div>
        </div>
        
        <div class="approval-card-footer">
            ${getApprovalButtons(proposal)}
        </div>
    `;
    
    return card;
}

function getApprovalButtons(proposal) {
    return `
        <button class="btn-approve" onclick="handleProposalDecision(${proposal.id}, 'KEEP_CAR')">
            ✅ Keep & Repair
        </button>
        <button class="btn-reject" onclick="handleProposalDecision(${proposal.id}, 'DISPOSE_CAR')">
            🗑️ Dispose
        </button>
    `;
}

async function handleProposalDecision(proposalId, decision) {
    try {
        const reasonInput = document.getElementById(`reason-${proposalId}`);
        const reason = reasonInput ? reasonInput.value.trim() : '';
        
        const response = await fetch(`/api/approvals/${proposalId}/decide`, {
            method: 'POST',
            headers: {
                'Content-Type': 'application/json'
            },
            body: JSON.stringify({
                decision: decision,
                reason: reason || `${decision === 'KEEP_CAR' ? 'Keep and repair' : 'Dispose'} decision by human reviewer`,
                approvedBy: 'Workshop User'
            })
        });
        
        if (response.ok) {
            const actionText = decision === 'KEEP_CAR' ? 'KEEP & REPAIR' : 'DISPOSE';
            showNotification(`✅ Decision: ${actionText} - Workflow will complete shortly`, 'success');
            
            const card = document.getElementById(`approval-${proposalId}`);
            if (card) {
                card.style.opacity = '0';
                card.style.transform = 'scale(0.95)';
                setTimeout(() => {
                    card.remove();
                    loadPendingApprovals();
                }, 300);
            }
        } else {
            const error = await response.json();
            showNotification(`❌ Error: ${error.error || 'Failed to record decision'}`, 'error');
        }
    } catch (error) {
        console.error('Error handling proposal decision:', error);
        showNotification('❌ Error recording decision', 'error');
    }
}

function startApprovalPolling() {
    if ("Notification" in window && Notification.permission === "default") {
        Notification.requestPermission();
    }
    
    loadPendingApprovals();
    
    if (approvalPollingInterval) {
        clearInterval(approvalPollingInterval);
    }
    approvalPollingInterval = setInterval(() => {
        loadPendingApprovals();
        if (processingCarIds.size > 0) {
            loadAllCars();
        }
    }, 2000);
}

function stopApprovalPolling() {
    if (approvalPollingInterval) {
        clearInterval(approvalPollingInterval);
        approvalPollingInterval = null;
    }
}
